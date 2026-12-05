# Knowledge bases

These debugging endpoints require `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. The knowledge API uses `/api/llm-application/open`;
multimodal retrieval uses `/api/zrag`.

| Method | Local path | Purpose |
| --- | --- | --- |
| POST, GET | `/zhipuai/knowledge` | Create or list knowledge bases |
| GET, PUT, DELETE | `/zhipuai/knowledge/{id}` | View, edit or delete a knowledge base |
| GET | `/zhipuai/knowledge/capacity` | Get usage |
| POST | `/zhipuai/knowledge/retrieve` | Text retrieval |
| POST | `/zhipuai/knowledge/retrieve/omni` | Multimodal retrieval |
| GET | `/zhipuai/knowledge/document?knowledge_id={id}` | List documents |
| GET, DELETE | `/zhipuai/knowledge/document/{id}` | View or delete a document |
| POST | `/zhipuai/knowledge/document/{id}` | Upload multipart `files` to a knowledge base |
| POST | `/zhipuai/knowledge/document/url` | Upload URLs |
| POST | `/zhipuai/knowledge/document/{id}/embedding` | Re-embed a document |
| POST | `/zhipuai/knowledge/document/{id}/images` | List parsed images |

`callback_header` in multipart uploads is a JSON object string; repeated
`custom_separator` parameters represent the separator list. The response is a
`JsonResult` containing the upstream `{code,message,timestamp,data}` envelope;
individual upload failures may be present in `data.failedInfos` even when `code=200`.

```sh
curl -X POST http://localhost:9003/zhipuai/knowledge \
  -H 'Content-Type: application/json' \
  -d '{"embedding_id":11,"name":"Example"}'
```

Real upstream behavior, including multipart encoding, has not yet been verified.
