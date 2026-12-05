# openai/intent — 意图理解

`tongyi-intent-detect-v3` 意图理解，走 OpenAI 兼容 `/chat/completions`。**三种模式完全由 System Message 决定**，不传 `tools` 参数。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/intent-detect-capability>
- 规划文档：`docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（P1）

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiIntentService` | 按官方模板拼 System Message；解析 `<tags>` / `<tool_call>` / `<content>`（DOTALL 正则） |
| `AliyunOpenaiIntentRequest` | `mode` / `text` / `intents` / `tools` / `history` / `model` / `systemPromptOverride` / `maxTokens` |
| `AliyunOpenaiIntentResponse` | `mode` / `intent` / `toolCalls[]` / `content` / `parseError` / `raw` / `requestId` |
| `AliyunOpenaiIntentController` | REST 入口 |

## 端点

| 方法 | 路径 |
| --- | --- |
| POST | `/api/v1/aliyun/openai/intent` |

## 模式

| `mode` | 必填 | 响应 |
| --- | --- | --- |
| `intent` | `intents{tag:desc}` | 纯文本：选中的 tag |
| `tool_call` | `tools[]` | `<tool_call>{name,arguments}</tool_call>`（单对象或数组） |
| `intent_and_tool_call` | `tools[]`（**不需要** `intents`） | `<tags>…</tags><tool_call>…</tool_call><content>…</content>` |

## 约束

- 解析失败（标签缺失 / JSON 非法 / `<tool_call>` 不存在）返回 `parseError=true` 并保留模型 `content` 原文到 `raw`，**不伪装成功**。
- `history[]` 透传为 `user` / `assistant` 多轮；信息不足时模型会反问。
- 本包是独立 REST 接口，**不改**机器人意图链路 `IntentRecognitionHelper`。
