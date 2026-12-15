# DeepSeek 机器人工具调用链

本文说明 `SpringAIDeepseekService` 如何使用机器人设置中发布的工具配置，以及工具实际在哪里执行。这里讨论的是机器人对话中的 Spring AI 工具调用，不是 DeepSeek 直连 REST 接口。

## 总览

`SpringAIDeepseekService` 不直接读取 `RobotToolsSettingsEntity`。机器人实体转换为 `RobotProtobuf` 时，已发布的工具配置先被转换成工具名并合并到 `RobotLlm.tools`；构建模型请求时，再根据工具名查找 `ToolCallback` 并放入请求的 options。

```text
RobotSettings（草稿 → 发布）
  → ConvertAiUtils.convertToRobotProtobuf
  → RobotLlm.tools（工具名列表）
  → SpringAIDeepseekService.createDeepseekRequest
  → BaseSpringAIService.applyRobotToolCallbacks
  → RobotToolCallbackResolver.resolveToolCallbacks
  → ToolCallback 写入请求 options
  → ChatClient 调用模型
  → 模型选择工具 → Spring AI 调用 ToolCallback → 工具结果返回模型
```

配置了工具并不意味着每条消息都会执行：模型是否选择工具取决于对话和模型行为。

## 1. 保存并发布工具设置

- [RobotSettingsEntity](../../robot_settings/RobotSettingsEntity.java) 持有已发布的 `toolsSettings` 和草稿 `draftToolsSettings`。
- [RobotToolsSettingsEntity](../../robot_tool/RobotToolsSettingsEntity.java) 保存总开关 `enabled` 和 `toolConfigs`；后者通过 converter 存储在 `tool_configs` 列中。每个 [RobotToolConfig](../../robot_tool/RobotToolConfig.java) 描述一个工具绑定及其开关等设置。
- [RobotSettingsRestService.publish](../../robot_settings/RobotSettingsRestService.java) 将草稿复制到发布版本。运行时转换读取的是发布版本，不直接读取草稿。

## 2. 已发布配置转换为工具名

[ConvertAiUtils.convertToRobotProtobuf](../../utils/ConvertAiUtils.java) 调用 `applyPublishedToolSettings`：

1. 读取 `entity.getSettings().getToolsSettings()`；设置不存在或总开关明确为 `false` 时，不合并该设置中的工具。
2. 遍历 `toolConfigs`；条目为 null 或其 `enabled` 明确为 `false` 时跳过。默认值为 `false`。
3. `resolveToolNames` 优先使用非空的 `name`。没有 `name` 时，根据 `bindingType` 选择：
   - `CLASS`：优先用 `methodName`；否则通过 `className` 扫描 `@Tool` 方法，使用注解名或方法名。
   - `SPRING_BEAN` / `FUNCTION_BEAN`：使用 `beanName`。
   - `MCP_TOOL`：优先用 `methodName`，其次用 `beanName`。
   - 不能按上述方式取名时，回退到 `key` 等配置值。
4. 将解析出的名称与 `RobotLlm` 原有的 `tools` 合并、去重，并写回 `llm.setTools(...)`；同时设置工具意图上下文。

例如，[RobotService](../../robot/RobotService.java) 在按机器人 UID 发起请求或加载完整机器人配置时会调用这个转换方法。

**注意**：总开关为 `false` 只会跳过从 `toolsSettings` 合并工具，并不会清空映射前已有的 `llm.tools`。因此不能把它视为清除所有历史工具名的操作。代码判断的是 `Boolean.FALSE.equals(...)`，`null` 也不等同于明确的 `false`。

## 3. DeepSeek 请求挂载工具回调

同步请求由 [SpringAIDeepseekService.processPromptSync](SpringAIDeepseekService.java) 构建并调用模型；流式请求从 [BaseSpringAIService.sendSseMessage](../../service/BaseSpringAIService.java) 经 [SseMessageHelper.processPromptSseWithContext](../../service/SseMessageHelper.java) 进入 `SpringAIDeepseekService.processPromptSse`。

两条路径都会调用 `createDeepseekRequest`，按供应商的 API 风格构造匹配的模型和 options：

| API 风格 | 挂载工具的位置 |
| --- | --- |
| Chat Completions | `createDeepseekOptions` 调用 `applyRobotToolCallbacks` |
| Responses | `createResponsesRequest` 调用 `applyRobotToolCallbacks` |

实际挂载逻辑在父类 [BaseSpringAIService.applyRobotToolCallbacks](../../service/BaseSpringAIService.java)：

1. 调用 `robotToolCallbackResolver.resolveToolCallbacks(llm.getTools(), DEFAULT_MAX_TOOL_INVOCATIONS)`；当前固定上限为 **3**。
2. 将解析到的回调写入 `ToolCallingChatOptions`。没有 resolver 或没有可用回调时，返回原 options。
3. 有回调时写入可用的 `toolContext`：`provider`、`model`、`maxToolInvocations`，以及存在时的 `robotUid`、`orgUid`、`messageUid`、`threadUid` 和候选 `visitorUid`。候选访客身份仍需工具侧验证。
4. `processPromptWithOptions` 将 options 放入请求 `Prompt`，随后通过 `ChatClient` 同步或流式调用模型。

DeepSeek 构造动态模型时，模型默认 options 不包含工具回调；回调随请求级 Prompt options 传入，以避免 Spring AI 合并默认 options 和请求 options 时重复添加工具。

## 4. 根据工具名查找可执行回调

[RobotToolCallbackResolver](../../utils/RobotToolCallbackResolver.java) 是社区模块中的接口。未装配实现 bean 时，`BaseSpringAIService` 不会通过此链路挂载机器人工具回调。

企业版的 [RobotToolCallbackResolverImpl](../../../../../../../../../../enterprise/ai/src/main/java/com/bytedesk/enterprise/ai/tool/utils/RobotToolCallbackResolverImpl.java)：

1. 从内置工具 provider 和外部 MCP provider 收集可用回调。内置 provider 最终通过 [RegistryManagedToolCallbackCollector](../../../../../../../../../../enterprise/ai/src/main/java/com/bytedesk/enterprise/ai/tool/utils/RegistryManagedToolCallbackCollector.java) 收集注册表管理的本地 `@Tool` 和 function bean 回调。
2. 按配置名称精确匹配；未匹配时尝试忽略大小写及分隔符的归一化匹配。重复指向同一运行时工具的名称会去重。
3. 通过 `ToolRestService.isRuntimeToolEnabled` 检查注册表开关；不可用或被禁用的工具不会挂载，并记录日志。
4. 使用 `ToolInvocationAuditService.wrap` 包装匹配的回调。同一次解析得到的回调共享调用计数器。

`RobotToolConfig` 在本链路中主要用于解析**名称**，不是由 DeepSeek 服务直接根据 `className`、`endpoint` 等字段创建并执行工具。必须有能按该名称匹配的已收集回调；仅添加一条配置本身不足以保证工具可调用。

## 5. 工具在哪里执行

模型返回工具调用后，由 Spring AI 工具调用机制调用相应的 `ToolCallback`，而不是 `SpringAIDeepseekService` 手写调用某个工具方法。企业版包装回调委托给 [ToolInvocationAuditService.execute](../../../../../../../../../../enterprise/ai/src/main/java/com/bytedesk/enterprise/ai/tool/ToolInvocationAuditService.java)：

- 超过共享调用上限时返回 `LIMIT_REACHED`，不执行原始回调。
- 创建调用记录；如果该调用需要审批，创建审批请求并返回 `PENDING_APPROVAL`，不立即执行。
- 无需审批时调用 `delegate.call(...)`，记录成功或失败；结果交回 Spring AI，供模型继续生成。

审批通过后的执行走 `executeApprovedToolCall`，是单独的后续路径。

## 排查与注意事项

- 检查设置是否已发布、总开关和目标条目的 `enabled` 是否开启；它们控制的是从该设置合并的工具，原有 `llm.tools` 需另行检查。
- 检查运行时工具名是否与 callback 定义名匹配。`name` 非空时会优先使用它，即使 `methodName` 也有值；没有对应回调时查日志 `Requested robot tools are not available`。
- 检查企业版 resolver、内置或 MCP provider 是否已装配，以及注册表中对应工具是否被禁用。注册表没有匹配条目时，`isRuntimeToolEnabled` 的当前实现默认允许，并非要求每个回调都必须有一条启用记录。
- 工具选择使用 provider 默认的自动模式，单次解析的共享调用上限当前固定为 3；达到上限后，包装回调不再执行底层工具。
- SSE 路径向 `createDeepseekRequest` 传入查询消息；当前 DeepSeek 同步路径传入 `null`，因此该路径不会从查询消息填充 `messageUid`、`threadUid` 或 `visitorUid`。
