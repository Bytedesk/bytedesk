# File parsing

These debugging endpoints require `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. Create an asynchronous task with multipart `file`,
`tool_type` (`lite`, `expert`, or `prime`), and optional `file_type`:

```sh
curl -X POST http://localhost:9003/zhipuai/file-parser/create \
  -F 'file=@document.pdf' -F 'tool_type=lite' -F 'file_type=PDF'
```

Poll `GET /zhipuai/file-parser/result/{taskId}/{formatType}` using `text` or
`download_link`. `POST /zhipuai/file-parser/sync` accepts `file` and optional
`file_type`, and uses the upstream `prime-sync` tool. A result can have status
`processing`, `succeeded`, or `failed`; callers should inspect it.
