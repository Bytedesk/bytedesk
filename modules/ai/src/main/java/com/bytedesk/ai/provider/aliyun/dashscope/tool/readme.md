# dashscope/tool — 工具调用

百炼 Function Calling 示例服务，演示如何让模型调用本地工具。

- 官方文档：<https://help.aliyun.com/zh/model-studio/function-calling>

## 类

| 类 | 说明 |
| --- | --- |
| `DashScopeToolService` | 接口：天气 / 时间 / 闹钟 / 数学工具调用，通用 `chat`，带记忆的数学示例 |
| `DefaultDashScopeToolService` | 默认实现（Spring AI `ChatClient` + `ToolCallback`） |
| `DashScopeToolCallingResult` | 调用结果 |

这是**示例 / 演示代码**，不是通用代理；生产工具调用请走 `chat/` 或业务层。
