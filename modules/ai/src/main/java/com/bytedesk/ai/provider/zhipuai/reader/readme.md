# Web reader

`POST /zhipuai/web-reader` accepts `url` and optional reader settings such as
`no_cache` and `return_format`. This debugging endpoint requires `bytedesk.debug=true`
and a configured `spring.ai.zhipuai.api-key`.

```sh
curl -X POST http://localhost:9003/zhipuai/web-reader \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com"}'
```
