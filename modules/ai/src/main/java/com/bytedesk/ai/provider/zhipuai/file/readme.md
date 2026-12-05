# Files

The debugging endpoints require `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. Upload files using multipart `file` and `purpose`;
list with `GET /zhipuai/file?purpose=batch`, download batch content with
`GET /zhipuai/file/{id}/content`, and delete with `DELETE /zhipuai/file/{id}`.
Listing supports the purposes `batch`, `code-interpreter`, and `agent`.

```sh
curl -X POST http://localhost:9003/zhipuai/file \
  -F 'file=@batch.jsonl' -F 'purpose=batch'
```
