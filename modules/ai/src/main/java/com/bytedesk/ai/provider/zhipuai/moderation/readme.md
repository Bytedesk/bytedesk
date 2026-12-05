# Content moderation

`POST /zhipuai/moderation` accepts `model` (default `moderation`) and `input` as
text, a multimodal object, or an array of multimodal objects. This debugging
endpoint requires `bytedesk.debug=true` and a configured `spring.ai.zhipuai.api-key`.

```sh
curl -X POST http://localhost:9003/zhipuai/moderation \
  -H 'Content-Type: application/json' \
  -d '{"input":"example text"}'
```
