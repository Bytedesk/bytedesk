# Moonshot Hosted Agent

Moonshot **Hosted Agents** sub-package. Wraps the Kimi Hosted Agents REST API (`kimi-api-version: 2026-09-01-beta`): agents, execution environments, sessions, the SSE event stream, artifacts, the session filesystem and session resources.

- Overview: <https://platform.kimi.com/docs/hosted-agents/overview>
- Quickstart: <https://platform.kimi.com/docs/hosted-agents/quickstart>
- Agents: <https://platform.kimi.com/docs/hosted-agents/agents> · Environments: <https://platform.kimi.com/docs/hosted-agents/environments>
- Sessions: <https://platform.kimi.com/docs/hosted-agents/sessions> · Session ops: <https://platform.kimi.com/docs/hosted-agents/session-operations>
- Event stream: <https://platform.kimi.com/docs/hosted-agents/event-stream>
- Files: <https://platform.kimi.com/docs/hosted-agents/files>
- Base URL: `https://api.moonshot.cn/v1` (same host as the model APIs, **but every endpoint except `/v1/files*` requires the `kimi-api-version` header**, otherwise `400 invalid_request_error`)
- Auth: `Authorization: Bearer {api-key}`

> **Creating a session does not start it.** A new session is `idle`; open the event stream first, then send the first `user.message` — only then does the session become `running`. Responses are passed through as raw JSON so they can be compared against the official docs.

## Files

| File | Description |
| --- | --- |
| `MoonshotHostedAgentProperties.java` | `@ConfigurationProperties("spring.ai.moonshot.hosted-agent")`: `enabled` / `base-url` / `api-key` / `api-version` / `default-model` / `default-environment-name` / `sse-read-timeout-seconds` |
| `MoonshotHostedAgentRestService.java` | Core service: auth + version header, JSON / multipart calls, SSE streaming with cursor resume, artifact / file download, raw-JSON helpers |
| `MoonshotHostedAgentController.java` | REST endpoints under `/moonshot/hosted-agent`; only loaded when `enabled=true`, every endpoint additionally requires `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

```properties
# Master switch; the controller and service are @ConditionalOnProperty on this key (default false)
spring.ai.moonshot.hosted-agent.enabled=true
# Base URL (optional), defaults to https://api.moonshot.cn/v1/
# spring.ai.moonshot.hosted-agent.base-url=https://api.moonshot.cn/v1
# API key (optional), falls back to spring.ai.moonshot.api-key when blank
# spring.ai.moonshot.hosted-agent.api-key=xxx
# Version header; every endpoint except /v1/files* rejects requests without it
spring.ai.moonshot.hosted-agent.api-version=2026-09-01-beta
# Defaults used by the convenience service methods
spring.ai.moonshot.hosted-agent.default-model=kimi-k3.1-pro
spring.ai.moonshot.hosted-agent.default-environment-name=bytedesk-hosted-agent-env
# SSE idle read timeout (seconds); 0 = no timeout
spring.ai.moonshot.hosted-agent.sse-read-timeout-seconds=600
# Debug endpoints switch
bytedesk.debug=true
```

## Resource model

| Resource | Description |
| --- | --- |
| **Agent** | Model, system prompt, tools, MCP servers, skills, plugins. Updates create a **new immutable version**; existing sessions keep the version they were created with |
| **Environment** | Cloud sandbox config (packages / networking / setup script). `build_status`: `building` → `ready` / `failed`; only `ready` versions can be bound to new sessions |
| **Session** | A frozen agent version + environment version + bound resources. `status`: `idle` / `running` / `stopping` / `terminated` |
| **Event** | `user.*` (input), `agent.*` (output), `session.*` (status). `agent.delta` only on the live stream when `include_deltas=true` |
| **Artifact** | A file the agent explicitly delivered via `save_artifact`; downloadable |
| **Session file** | Any file in the session sandbox; browse one directory at a time with `prefix` |

## Endpoints

### Agents

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/hosted-agent/agents` | `POST /v1/agents` | Create; body `name` (required), `model` (string or `{ "id": … }`), `system`, `tools`, `description`, `metadata`, `mcp_servers`, `skills`, `plugins`, `multiagent` |
| `GET /moonshot/hosted-agent/agents?excludeMultiagent=` | `GET /v1/agents` | List |
| `GET /moonshot/hosted-agent/agents/{agentId}` | `GET /v1/agents/{id}` | Get |
| `PATCH /moonshot/hosted-agent/agents/{agentId}` | `PATCH /v1/agents/{id}` | Update → new version; optional `version` for optimistic concurrency (409 on mismatch) |
| `POST /moonshot/hosted-agent/agents/{agentId}/archive` | `POST /v1/agents/{id}/archive` | Archive (irreversible, 204 upstream) |
| `GET /moonshot/hosted-agent/agents/{agentId}/versions` | `GET /v1/agents/{id}/versions` | Version history |

### Environments

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/hosted-agent/environments` | `POST /v1/environments` | Create; `config` required, `{"type":"cloud"}` uses defaults |
| `GET /moonshot/hosted-agent/environments` | `GET /v1/environments` | List (`pageSize` / `pageToken` / `includeArchived`) |
| `GET /moonshot/hosted-agent/environments/{id}` | `GET /v1/environments/{id}` | Get (poll `build_status` until `ready`) |
| `PATCH /moonshot/hosted-agent/environments/{id}` | `PATCH /v1/environments/{id}` | Update; submit the full `config` to keep |
| `POST /moonshot/hosted-agent/environments/{id}/archive` | `POST /v1/environments/{id}/archive` | Archive (204) |
| `DELETE /moonshot/hosted-agent/environments/{id}` | `DELETE /v1/environments/{id}` | Delete (archived only, 204) |

### Sessions

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/hosted-agent/sessions` | `POST /v1/sessions` | Create; `agent_id` + `environment_id` required; optional `agent_version` / `title` / `metadata` / `agent_overrides` / `resources` |
| `GET /moonshot/hosted-agent/sessions` | `GET /v1/sessions` | List (`pageSize` / `pageToken` / `order` / `agentId` / `includeArchived`) |
| `GET /moonshot/hosted-agent/sessions/{id}` | `GET /v1/sessions/{id}` | Get |
| `PATCH /moonshot/hosted-agent/sessions/{id}` | `PATCH /v1/sessions/{id}` | Update `title` / `metadata` / `agent_overrides` |
| `POST /moonshot/hosted-agent/sessions/{id}/archive` | `POST /v1/sessions/{id}/archive` | Archive → `terminated` (204); cannot archive while `running` |
| `DELETE /moonshot/hosted-agent/sessions/{id}` | `DELETE /v1/sessions/{id}` | Delete (terminated only, 204) |

### Events

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/hosted-agent/sessions/{id}/messages` | `POST /v1/sessions/{id}/events` | Convenience: send a `user.message` text; body `{"text": "…"}` |
| `POST /moonshot/hosted-agent/sessions/{id}/events` | `POST /v1/sessions/{id}/events` | Send raw events; body `{"events": [...]}` (202 upstream) |
| `POST /moonshot/hosted-agent/sessions/{id}/interrupt` | `POST /v1/sessions/{id}/events` | Send `user.interrupt` to stop the current turn |
| `GET /moonshot/hosted-agent/sessions/{id}/events` | `GET /v1/sessions/{id}/events` | Page history (`pageSize` / `pageToken` / `order`); response has `items`, `next_page_token`, `stream_cursor` |
| `GET /moonshot/hosted-agent/sessions/{id}/events/stream` | `GET /v1/sessions/{id}/events/stream` | SSE live stream; query `cursor` (first subscribe: `cursor=now`), `includeDeltas=true`; header `Last-Event-ID` for resume |

### Artifacts / session files / resources

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `GET /moonshot/hosted-agent/artifacts?sessionId=` | `GET /v1/artifacts?session_id=` | List artifacts |
| `GET /moonshot/hosted-agent/artifacts/{id}/content` | `GET /v1/artifacts/{id}/content` | Download artifact (binary) |
| `GET /moonshot/hosted-agent/sessions/{id}/filesystem?prefix=` | `GET /v1/sessions/{id}/filesystem` | List session files (one level) |
| `GET /moonshot/hosted-agent/sessions/{id}/filesystem/raw?path=` | `GET /v1/sessions/{id}/filesystem/raw` | Download session file (binary) |
| `POST /moonshot/hosted-agent/sessions/{id}/resources` | `POST /v1/sessions/{id}/resources` | Bind an uploaded file; body `{"file_id": "…"}` |
| `DELETE /moonshot/hosted-agent/sessions/{id}/resources/{rid}` | `DELETE /v1/sessions/{id}/resources/{rid}` | Unbind a resource |

## Quickstart walkthrough

```bash
# 1. Pick (or create) an agent and list it
curl "http://127.0.0.1:9003/moonshot/hosted-agent/agents"

# 2. Create an execution environment, then poll until build_status=ready
curl -X POST "http://127.0.0.1:9003/moonshot/hosted-agent/environments" \
  -H "Content-Type: application/json" \
  -d '{"name":"PPT 制作环境","config":{"type":"cloud"}}'
curl "http://127.0.0.1:9003/moonshot/hosted-agent/environments/env_xxx"

# 3. Create a session (idle; does not start anything)
curl -X POST "http://127.0.0.1:9003/moonshot/hosted-agent/sessions" \
  -H "Content-Type: application/json" \
  -d '{"agent_id":"agent_xxx","environment_id":"env_xxx","title":"生成金融市场分析 PPT"}'

# 4. Terminal A: subscribe to the live event stream first
curl -N "http://127.0.0.1:9003/moonshot/hosted-agent/sessions/sesn_xxx/events/stream?cursor=now" \
  -H "Accept: text/event-stream"

# 5. Terminal B: send the first message to start the turn
curl -X POST "http://127.0.0.1:9003/moonshot/hosted-agent/sessions/sesn_xxx/messages" \
  -H "Content-Type: application/json" \
  -d '{"text":"汇总近两天的金融行业股票情况，生成一个晨会 PPT。"}'

# 6. When session.status=idle arrives, list and download artifacts
curl "http://127.0.0.1:9003/moonshot/hosted-agent/artifacts?sessionId=sesn_xxx"
curl -o output.pptx "http://127.0.0.1:9003/moonshot/hosted-agent/artifacts/arti_xxx/content"

# 7. (Optional) browse intermediate files and download one
curl "http://127.0.0.1:9003/moonshot/hosted-agent/sessions/sesn_xxx/filesystem?prefix=output"
curl -o report.pptx "http://127.0.0.1:9003/moonshot/hosted-agent/sessions/sesn_xxx/filesystem/raw?path=output/report.pptx"
```

### SSE stream format

Each frame has `id`, `event`, `data`. The stream opens with a `control` message carrying the current resume cursor; keep-alive is `: hb` every 30 s (filtered out). `event: error` means the stream itself failed and the server will close.

```text
event: control
id: 4096
data: {"cursor":"4096","reason":"tail"}

event: session.status
data: {"id":"sevt_…","type":"session.status","processed_at":"2026-09-01T08:00:01Z","data":{"status":"running"}}

event: agent.message
data: {"id":"sevt_…","type":"agent.message","processed_at":"2026-09-01T08:00:20Z","data":{"content":[{"type":"text","text":"PPT 已生成。"}]}}

event: session.status
data: {"id":"sevt_…","type":"session.status","processed_at":"2026-09-01T08:00:21Z","data":{"status":"idle","stop_reason":{"type":"end_turn"}}}
```

The local bridge forwards each upstream frame with the KHA event `type` as the SSE event name. **Resume**: pass the last received frame `id` as `cursor` or `Last-Event-ID`; `cursor` wins if both are present. Use `stream_cursor` from a history page (not `next_page_token`) to continue the live stream after reading history, and de-duplicate by the KHA event `id`.

### Session status

| Status | Meaning |
| --- | --- |
| `idle` | Waiting for input or the current turn ended. `stop_reason.type` = `end_turn` / `requires_action` |
| `running` | Executing the current turn |
| `stopping` | Stop accepted, winding down |
| `terminated` | Archived; read-only |

## Error responses

The controller returns upstream bodies as-is on success and wraps local failures in the same `{"error":{"type","message"}}` shape:

| `error.type` | Meaning |
| --- | --- |
| `service_unavailable` | `bytedesk.debug` is false |
| `invalid_request_error` | Missing required local field (`agent_id` / `environment_id` / `text` / `events` / `file_id`) |
| `upstream_error` | Exception while calling Kimi (message included) |
| Kimi's own types | `invalid_parameter_error` (400), `authentication_error` (401), `resource_not_found_error` (404), `conflict_error` (409), `rate_limit_reached_error` (429, honor `Retry-After`), `server_error` (500) — passed through from the upstream response |

Binary endpoints (`artifacts/{id}/content`, `filesystem/raw`) use HTTP status codes instead: `403` when debug is off, `400` for blank ids / paths, `500` for upstream failures.

## Using in code

```java
@Autowired
private MoonshotHostedAgentRestService hostedAgentService;

// Agent → Environment → Session
String agent = hostedAgentService.createAgent("调研助手", "kimi-k3.1-pro", "你是一个严谨的调研助手。", null, null);
String agentId = MoonshotHostedAgentRestService.extractAgentId(agent);

String environment = hostedAgentService.createEnvironment("调研环境", Map.of("type", "cloud"), null);
String environmentId = MoonshotHostedAgentRestService.extractEnvironmentId(environment);

String session = hostedAgentService.createSession(agentId, environmentId, Map.of("title", "代码仓库调研"));
String sessionId = MoonshotHostedAgentRestService.extractSessionId(session);

// Subscribe first (resume-capable), then send the first message
try (MoonshotHostedAgentRestService.EventStream stream = hostedAgentService.streamEvents(sessionId, "now", null, false,
        data -> {
            String type = MoonshotHostedAgentRestService.extractEventType(data);
            if ("agent.message".equals(type)) {
                System.out.println(MoonshotHostedAgentRestService.extractMessageText(data));
            } else if ("session.status".equals(type)
                    && "idle".equals(MoonshotHostedAgentRestService.extractSessionStatus(data))) {
                stream.close();
            }
        },
        error -> error.printStackTrace())) {
    hostedAgentService.sendUserMessage(sessionId, "请分析这份数据并给出结论。");
    stream.await();
}

// History + resume cursor, artifacts, filesystem, resources
String history = hostedAgentService.listEvents(sessionId, 50, null, "asc");
String cursor = MoonshotHostedAgentRestService.extractStreamCursor(history);
String artifacts = hostedAgentService.listArtifacts(sessionId, 20, null);
byte[] pptx = hostedAgentService.downloadArtifactContent("arti_xxx");
String files = hostedAgentService.listSessionFilesystem(sessionId, "output");
hostedAgentService.addSessionFileResource(sessionId, "file_xxx");

// Lifecycle
hostedAgentService.interrupt(sessionId);
hostedAgentService.archiveSession(sessionId);   // must be idle first
hostedAgentService.deleteSession(sessionId);    // must be terminated first

// Unavailable (no API key) → false
boolean available = hostedAgentService.isAvailable();
```

## Implementation notes

- **Conditional loading**: both the service and controller are `@ConditionalOnProperty("spring.ai.moonshot.hosted-agent.enabled")`, so nothing is instantiated unless the feature is switched on. Within the controller, every method still checks `bytedesk.debug`.
- **Headers**: `Authorization: Bearer` + `kimi-api-version` are applied as default headers on the shared `RestClient`; SSE additionally sets `Accept: text/event-stream` and `Last-Event-ID` when no `cursor` query is given.
- **Raw JSON pass-through**: bodies are fetched as `String` and returned untouched, bypassing the Spring 7 Jackson 3 `HttpMessageConverter` incompatibility (same approach as the `zhipuai/managedagent` sub-package). Static `extract*` helpers parse `id` / `items` / `next_page_token` / `stream_cursor` / event `type` / `status` / message text with the Jackson 2 `ObjectMapper`.
- **204 endpoints**: archive / delete / unbind return no body upstream; the service returns a small `{"archived":true,"uri":…}` / `{"deleted":true,"uri":…}` JSON so the controller can reply with `application/json`.
- **Streaming**: `streamEvents` reads on a Java 21 virtual thread, parses `data:` lines and ignores `:` keep-alive frames; `streamEventsToEmitter` bridges to a Spring `SseEmitter` and closes the upstream subscription when the client disconnects or the emitter times out. The stream is live-only by default — combine with `listEvents` + `stream_cursor` to avoid missing events.
