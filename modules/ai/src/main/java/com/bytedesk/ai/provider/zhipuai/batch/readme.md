# Batches

The debugging endpoints require `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. Create and list batches at `/zhipuai/batch`,
retrieve at `/zhipuai/batch/{id}`, and cancel with
`POST /zhipuai/batch/{id}/cancel`. Upload the input file with purpose `batch` first.

```sh
curl -X POST http://localhost:9003/zhipuai/batch \
  -H 'Content-Type: application/json' \
  -d '{"input_file_id":"file-id"}'
```
