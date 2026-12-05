# Langfuse AI 观测后端（可选）

> 规划文档：[docs/plans/2026-11-30-langfuse-integration-plan.md](../../../docs/plans/2026-11-30-langfuse-integration-plan.md)。
> 定位：为客服 AI 同步/流式链路提供 trace 查看（模型、耗时、状态、provider 实际提供的 token 用量）。
> **非目标**：prompt 管理、评测、打分、前端入口、AI Gateway、迁移 Zipkin 数据。

## 1. 两种启动关键字（存储均复用仓库已有 compose）

| 关键字 | 容器 | 适用场景 |
| --- | --- | --- |
| `langfuse` | **3 个**：`langfuse-web` `langfuse-worker` `langfuse-clickhouse` | 需显式同时选择 `postgresql` + `minio`（校验失败则报错，不静默切换） |
| `langfuse-standalone` | **同上 3 个** | 自动选中 `postgresql` + `minio`；显式写了 mysql/oracle/kingbase 时报错 |

两种关键字共用 `compose/compose-langfuse.yaml`（web + worker + ClickHouse）。**PostgreSQL / Redis / MinIO 均复用仓库已有的 `compose-postgresql.yaml` / `compose-redis.yaml` / `compose-minio.yaml`**（服务名 `bytedesk-postgresql` / `redis-bytedesk` / `minio-bytedesk`），不另建独立存储容器；`langfuse-standalone` 只是免去了手动写 `postgresql minio`。
**ClickHouse 为 Langfuse 专有存储，不可复用。** Langfuse 自身卷（`bytedesk_langfuse_clickhouse_*`）独立，`down` 默认保留。

`langfuse` **不加入** `all` 或 `obs`；只有显式选择才会创建 Langfuse 容器。

### 前置条件（不满足时 `start.sh` 报错退出，不静默切换）

```bash
./start.sh postgresql minio langfuse    # ✅ 显式 postgresql + minio
./start.sh langfuse-standalone          # ✅ 自动选中 postgresql + minio
./start.sh mysql langfuse               # ❌ 报错：Langfuse 无 MySQL 的 Prisma 连接器
./start.sh langfuse                     # ❌ 报错：未选择 minio（默认 target=all 也不会隐式放行）
```

- **PostgreSQL**：复用 `bytedesk-postgresql`，但 Langfuse 使用**独立 database**（默认 `langfuse`），脚本自动创建并执行 `ALTER DATABASE ... SET timezone TO 'UTC'`。原因：bytedesk 实例为 `Asia/Shanghai`，Langfuse/Prisma 以 UTC 存储时间，共用实例时区不一致可能导致 trace 时间戳偏移。
- **Redis**：复用 `redis-bytedesk`，Langfuse 默认使用 `database 1`（bytedesk 占用 `0`）。BullMQ 硬性要求 `--maxmemory-policy noeviction`（eviction 会丢任务）；当前 compose-redis 未固定版本与策略，复用前请在 `compose-redis.yaml` 中固定 `redis:7` 并追加该参数（会同时影响 bytedesk 自身）。
- **MinIO**：必须已显式启动，且为 Langfuse 创建**独立 bucket**（默认 `langfuse`）和**仅限该 bucket 读写的受限 access key**；**不得使用 `MINIO_ROOT_USER`**。

## 2. 密钥初始化（管理员手动，脚本不自动生成）

所有密钥均需由管理员生成后写入受保护的 `.env`（`chmod 600`）。缺失时 `start.sh` 在启动前报错，**不会**退化为不安全默认值，也**不会**启动半配置栈。

```bash
# 在 deploy/docker 目录执行；.env 中对应项为空占位符时填入
{
  echo "LANGFUSE_SALT=$(openssl rand -hex 16)"
  echo "LANGFUSE_ENCRYPTION_KEY=$(openssl rand -hex 32)"
  echo "LANGFUSE_NEXTAUTH_SECRET=$(openssl rand -hex 32)"
  echo "LANGFUSE_CLICKHOUSE_PASSWORD=$(openssl rand -hex 16)"
  echo "LANGFUSE_S3_SECRET_ACCESS_KEY=$(openssl rand -hex 16)"   # 受限 key 的 secret
} 
```

| 变量 | 用途 | 来源 |
| --- | --- | --- |
| `LANGFUSE_SALT` / `LANGFUSE_ENCRYPTION_KEY` / `LANGFUSE_NEXTAUTH_SECRET` | Langfuse 安全密钥 | 管理员生成 |
| `LANGFUSE_CLICKHOUSE_PASSWORD` | ClickHouse | 管理员生成 |
| `LANGFUSE_DATABASE_URL` | PostgreSQL | 从 `.env` 已有 `POSTGRES_USER/PASSWORD` 派生（不重复生成） |
| `LANGFUSE_REDIS_PASSWORD` | Redis | 复用 `REDIS_PASSWORD` |
| `LANGFUSE_S3_ACCESS_KEY_ID` / `_SECRET_ACCESS_KEY` | S3 | **新建**受限 key（勿用 root） |

- **不要**把 Basic Auth、salt、encryption key 写入 `.env.app` 或提交到仓库；`.env.app` 用于 watchdog 重建，可能保存敏感数据。
- 更改凭据 / 镜像 tag / `NEXTAUTH_URL` 的升级与轮换须按官方规则执行；**不允许以删除卷作为常规修复**。
- `stop` / `down` 默认保留卷；删除数据必须另行明确授权。

## 3. 首次初始化与访问

启动后等待 2–3 分钟（`curl -sf http://127.0.0.1:13010/api/public/health`），浏览器打开 <http://127.0.0.1:13010>：
**Langfuse 没有默认账号**——点击 Sign up 创建首个用户，再创建组织与项目，然后在项目设置中取得 **public / secret key**（用于下文 OTLP Basic 认证）。

- web 默认仅 loopback `127.0.0.1:13010`（Q4）；对象存储沿用已有 MinIO 端口（`19000`/`19001`）。端口冲突时通过 `LANGFUSE_WEB_PORT` 覆盖，不保证机器上空闲。
- 数据库、队列、ClickHouse **不发布到宿主机**；远程访问须通过受控的 TLS 反向代理与网络策略。
- 官方建议单机至少 4 核、16 GiB、100 GiB 磁盘；Compose 单机部署不提供高可用，备份/恢复为上线前置条件。

## 4. 启用应用导出（与组件启动分开）

启动 Langfuse 组件**不会**自动开启应用上报，必须另行显式配置。两个独立的 Spring 属性开关（定义在 `properties/<profile>/langfuse.properties`，默认均 `false`）：

| 环境变量 | 作用 |
| --- | --- |
| `BYTEDESK_LANGFUSE_ENABLED` | Langfuse 导出总开关；**不**影响用户独立启用的 Zipkin/OTel |
| `BYTEDESK_LANGFUSE_CONTENT_ENABLED` | 仅在 `ENABLED=true` 时生效；允许向**当前 tracing 管道**追加 prompt/completion/tool 内容（敏感，需数据授权） |

自托管直连（应用容器内，走 Compose 服务名）需在 `.env` 中同时开启 OTel 导出并排除 Brave（二者共存时 Brave 胜出）：

```bash
BYTEDESK_LANGFUSE_ENABLED=true
MANAGEMENT_TRACING_ENABLED=true
MANAGEMENT_TRACING_SAMPLING_PROBABILITY=1.0          # 仅验收用；生产采样由部署方设置
MANAGEMENT_OPENTELEMETRY_ENABLED=true
MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT=http://langfuse-web:3000/api/public/otel/v1/traces
MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_TRANSPORT=http
# Basic base64(<public_key>:<secret_key>)
LANGFUSE_OTLP_AUTHORIZATION_HEADER=Basic <base64>
LANGFUSE_OTLP_INGESTION_VERSION=4
SPRING_AUTOCONFIGURE_EXCLUDE=org.springframework.boot.micrometer.tracing.brave.autoconfigure.BraveAutoConfiguration
MANAGEMENT_ZIPKIN_TRACING_ENABLED=false              # 单 exporter 直连，不同时保留 Zipkin（Q2）
```

- 源码本地运行（非容器）时 endpoint 改为 `http://127.0.0.1:13010/api/public/otel/v1/traces`。
- **远程 Langfuse**：不启动本地栈，仅设置上述开关并填远程 endpoint（推荐 HTTPS）；账号、数据驻留与授权由部署方负责。
- `restart.sh` 等价 `docker restart`，**不会**应用新环境变量；修改后须重新执行 `./start.sh`（`compose up -d` 重建容器）。
- `BYTEDESK_LANGFUSE_ENABLED=false` **不会**禁用用户独立启用的 Zipkin 或其他 OTel。

### 隐私

- `CONTENT_ENABLED=false` 时内容过滤器不注册，导出 payload 不含 prompt/completion/tool 内容。
- `CONTENT_ENABLED=true` 是**受支持的正式配置路径**，但 `ObservationFilter` 作用于当前 registry 的**所有** handler，内容会随所有已启用 exporter 一并导出（Zipkin / Collector 同样可见）。开启前确认所有 exporter 的数据授权与保留期。
- 直连 exporter 会发送该管道中**所有**已采样 span（不只 AI），可能含 HTTP URL、异常或业务属性，须评估数据最小化。
- 会话/用户/租户明文本期**不默认上报**（Q7）。

## 5. 停止、删除与重启

| 命令 | 范围 | 说明 |
| --- | --- | --- |
| `./stop.sh langfuse-only` | 仅 3 个 Langfuse 容器 | service 级 `stop`，**不停止/删除**微语应用及既有中间件（含复用的 PG/Redis/MinIO），保留卷 |
| `./stop.sh langfuse-only down` | 仅 3 个 Langfuse 容器 | service 级 `rm`，保留卷 |
| `./stop.sh postgresql minio langfuse` | 组合栈 | 与启动关键字一致，遵循组合语义 |
| `./stop.sh langfuse down` | **整个组合栈**（默认 db/mq/target） | ⚠️ 不是"只删除 Langfuse"；Compose `down` 影响整项目 |
| `./restart.sh langfuse` | 3 个 Langfuse 容器 | 按依赖顺序：clickhouse → web/worker |

**不要**在共享 project 上执行无服务范围的 `down` 来"只删除 Langfuse"。

## 6. Ollama 观测覆盖（规划 §3.5，Q10/Q11）

Spring AI 2.1.0 的 `OllamaChatModel` / `OllamaEmbeddingModel` 内置 observation，但 `Builder.observationRegistry` 默认 `NOOP`；且 ChatClient 的 registry **不会**自动传播到 ChatModel，两层必须各自注入。已落地：| 路径 | 入口 | 状态 |
| --- | --- | --- |
| A 默认 bean | `SpringAIOllamaChatConfig#bytedeskOllamaChatModel` | ✅ 已注入 registry |
| B 多租户动态模型（生产） | `SpringAIOllamaService#createOllamaChatModel` | ✅ 已注入 registry |
| C 调试 Controller | `SpringAIOllamaChatController` 各端点 | ✅ 复用带 registry 的 builder |
| F Embedding | `SpringAIOllamaEmbeddingConfig` | ✅ 已注入 registry |
| D 直连 HTTP | `/laya` → `RestClient` 调 `/v1/systemone` | ⚠️ **未覆盖**：不经 Spring AI，无 generation span（仅有 Boot HTTP span） |
| E ollama4j | `Ollama4jChatController` 的 `generate`/`chat` | ⚠️ **未覆盖**：第三方库无法注入 registry，不自造 span |

Langfuse 侧语义：model 名（如 `qwen3:0.6b`）由 `gen_ai.request.model` 直接携带；token 来自 Ollama 原生 `prompt_eval_count`/`eval_count`；**Ollama 不返回费用**，成本为空/0 属预期。Ollama 使用原生 `/api/chat`，不是 OpenAI 兼容端点。

## 7. Span 属性（对齐 Spring AI Observability 文档）

参考 [Spring AI Observability](https://docs.spring.io/spring-ai/reference/observability/index.html)。本项目在框架内置键之上补充了以下内容：

| 层 | 键 | 来源 | 说明 |
| --- | --- | --- | --- |
| ChatClient（低基数） | `gen_ai.operation.name`=framework、`gen_ai.system`=spring_ai、`spring.ai.kind`、`spring.ai.chat.client.stream` | 框架 + `CustomChatClientObservationConvention` | 指标与 trace 均有 |
| ChatClient（高基数） | `gen_ai.request.model`、`spring.ai.chat.client.conversation.id`、**`spring.ai.chat.client.advisors`**、**`spring.ai.chat.client.tool.names`** | `CustomChatClientObservationConvention` | 后两者为官方文档定义键，本次补充；advisors 取 `Advisor#getName()`，tool.names 取 `ToolCallingChatOptions#getToolCallbacks()` 定义名 |
| ChatModel（高基数） | `gen_ai.usage.input_tokens` / `output_tokens` / `total_tokens`、`gen_ai.request.temperature` 等 | 框架内置（需 registry 注入，见 §6） | provider 实际提供才有值，缺失不虚构为 0 |
| 内容（仅 `CONTENT_ENABLED=true`） | `gen_ai.prompt`、`gen_ai.completion`、`gen_ai.tool.call.arguments`/`result` | `LangfuseContentObservationFilter` | Langfuse OTel 映射键；工具内容**同时**写入官方同名键 `spring.ai.tool.call.arguments`/`result`，便于通用后端识别 |
| Tool Calling（低基数） | `gen_ai.operation.name`=execute_tool、`gen_ai.tool.definition.name`、`gen_ai.tool.type` | 框架内置 | |

- 内容过滤器对单条属性做 16000 字符截断并追加 `...[truncated N chars]`，不记录密钥/Authorization。
- **会话键待实测**（规划 §3.3）：convention 读取官方文档键 `spring.ai.chat.client.conversation.id`；基类通过 `MemoryAdvisor.CONVERSATION_ID`（`chat_memory_conversation_id`）传入 advisor 参数，该参数是否出现在 `ChatClientObservationContext` 需按真实链路验证，当前不承诺自动映射。
- 本期**不**开启框架的 `spring.ai.chat.observations.log-prompt` / `log-completion` / `spring.ai.tools.observations.include-content`（仅日志，且不受 Langfuse 开关控制）；内容统一经 `content-enabled` 开关走过滤器。

## 8. 故障排查

| 现象 | 排查 |
| --- | --- |
| `required variable LANGFUSE_* is missing` | 按 §2 生成密钥写入 `.env` |
| `langfuse (reuse mode) requires PostgreSQL` | 改用 `./start.sh postgresql minio langfuse` 或 `langfuse-standalone` |
| 容器启动但 UI 不可达 | `docker compose logs langfuse-web`；检查 `NEXTAUTH_URL` 与浏览器地址一致 |
| 应用无 trace | 确认 `BYTEDESK_LANGFUSE_ENABLED`、`MANAGEMENT_OPENTELEMETRY_ENABLED`、采样率、Basic 认证、`SPRING_AUTOCONFIGURE_EXCLUDE` 排除 Brave；`docker compose config` 核对实际值 |
| OTLP 401 | Basic 头需 `base64(public_key:secret_key)`，注意末尾换行/空格 |
| trace 延迟最长 10 分钟 | 确认 `LANGFUSE_OTLP_INGESTION_VERSION=4` 头已发送 |

参考：[Langfuse Spring AI](https://langfuse.com/integrations/frameworks/spring-ai) · [Langfuse OpenTelemetry](https://langfuse.com/integrations/native/opentelemetry) · [自托管 Docker Compose](https://langfuse.com/self-hosting/deployment/docker-compose)
