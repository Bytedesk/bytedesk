# 文件

调试接口要求 `bytedesk.debug=true`，并配置 `spring.ai.zhipuai.api-key`。
通过 multipart 上传 `file` 和 `purpose`；支持列表、批处理文件内容下载和删除。
列表的 `purpose` 必填，可选 `batch`、`code-interpreter`、`agent`；路径和示例见 [英文说明](readme.md)。
