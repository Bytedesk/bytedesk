# 文件解析

调试接口要求 `bytedesk.debug=true`，并配置 `spring.ai.zhipuai.api-key`。
异步接口 `/zhipuai/file-parser/create` 使用 multipart 上传 `file`、`tool_type`
（`lite`、`expert` 或 `prime`）及可选的 `file_type`。
通过 `/zhipuai/file-parser/result/{taskId}/{formatType}` 获取文本或下载链接。
同步接口 `/zhipuai/file-parser/sync` 固定使用 `prime-sync`。
结果可能为 `processing`、`succeeded` 或 `failed`，调用方需检查状态；示例见 [英文说明](readme.md)。
