# 知识库

调试接口要求 `bytedesk.debug=true`，并配置 `spring.ai.zhipuai.api-key`。
支持知识库管理、文本及全模态检索、文档上传和管理；接口清单及示例见 [英文说明](readme.md)。

文件上传使用 multipart `files`，`callback_header` 为 JSON 对象字符串，重复的
`custom_separator` 表示分隔符列表。返回的 `JsonResult.data` 保留上游响应；
即使上游 `code=200`，也需检查 `data.failedInfos` 中的单文件失败信息。
尚未完成真实上游联调，包括 multipart 编码验证。
