<!--
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved.
-->
# docker

One compose file per image, all collected in the [`compose/`](./compose/) folder, freely combined via `start.sh`/`stop.sh` keyword arguments. No more db/mq/scenario layered files. The root folder only keeps the readme docs, launcher scripts and `.env` config.

## Quick Start

```bash
# clone project
git clone https://github.com/Bytedesk/bytedesk.git
cd bytedesk/deploy/docker

# configure environment variables (adjust passwords/keys as needed)
cp .env.example .env

# start the default full stack (postgresql + artemis + redis + elasticsearch + bytedesk app)
./start.sh

# visit http://127.0.0.1:9003, default account admin@email.com / admin
```

## Common Commands

```bash
# default full stack (equals ./start.sh all)
./start.sh
./stop.sh              # stop
./stop.sh down         # remove containers (volumes kept)

# restart (equals docker restart, keeps container config; no args = restart all)
./restart.sh freeswitch   # restart FreeSWITCH only
./restart.sh call         # restart freeswitch + mrcp
./restart.sh app          # restart bytedesk app only
./restart.sh              # restart all (dependency order, app last)

# middleware only (for local source development)
./start.sh middleware
./stop.sh middleware down

# switch database / message queue (choose 1 db, 1 mq; db defaults to postgresql)
./start.sh postgresql rabbitmq middleware
./start.sh mysql middleware               # use MySQL (default is now postgresql; must be explicit)
./start.sh mysql rabbitmq all             # MySQL + RabbitMQ full stack
./start.sh oracle middleware
./start.sh kingbase all
./stop.sh mysql down                      # stop/down must match the keywords used at start

# call center (call = freeswitch + mrcp; mysql/postgresql only)
./start.sh call all
./start.sh call middleware
./stop.sh call middleware down

# WebRTC audio/video (webrtc = coturn + janus)
./start.sh webrtc all
./start.sh livekit all    # optional LiveKit server; configure .env first
./start.sh asterisk all   # optional Asterisk SIP PBX; opt-in, works with defaults
./start.sh call webrtc middleware obs minio mrcp searxng   # free combination
./stop.sh call webrtc middleware obs minio mrcp searxng down

# optional components (any combination)
./start.sh all minio searxng james
./start.sh middleware obs        # obs = prometheus + grafana + zipkin + otelcol
./stop.sh middleware obs
./start.sh middleware logstash kibana
./stop.sh middleware logstash kibana down

# view log
docker logs -f bytedesk -n 100
# view log dir
sudo ls -lh /var/lib/docker/volumes/bytedesk_log_data/_data/
# pull latest image
docker pull registry.cn-hangzhou.aliyuncs.com/bytedesk/bytedesk:latest
```

## Keyword Reference

| Category | Keywords (alias) | Notes |
| --- | --- | --- |
| Database (pick 1, default postgresql) | `postgresql`(pg) `mysql` `oracle` `kingbase`(kingbase9) | auto-created |
| Message queue (pick 1, default artemis) | `artemis` `rabbitmq` | |
| Core middleware | `redis` `elasticsearch`(es) | always included |
| Call center | `freeswitch` `mrcp`, combo `call` | call supports mysql/postgresql only |
| WebRTC | `coturn` `janus`, combo `webrtc`; `livekit` | LiveKit is independent and opt-in; see [LiveKit deployment](./readme/readme.livekit.md) |
| SIP PBX | `asterisk` | Optional Asterisk PBX (`andrius/asterisk`), independent of FreeSWITCH and opt-in (not part of `all`/`call`); see [Asterisk deployment](./readme/readme.asterisk.md) |
| Search/storage | `searxng`(search) `minio` `rustfs` `neo4j` | rustfs = S3-compatible storage, Apache 2.0 MinIO successor; enterprise feature |
| Mail server | `james` | Apache James private mail server for internal employee email (collaboration); lightweight mails (notifications/codes) still best via third-party SMTP, see [James docs](./readme/readme.james.md) |
| File preview | `gotenberg` | Office→PDF conversion sidecar, enterprise feature; enable via `BYTEDESK_PREVIEW_CONVERT_ENABLED=true` + `BYTEDESK_PREVIEW_CONVERT_MODE=remote` |
| Logging | `logstash` `kibana` | depends on elasticsearch |
| Observability | `prometheus` `grafana` `zipkin` `otelcol`(opentelemetry), combo `obs` | tracing backend: zipkin (Brave) or otelcol (OTLP), see [observability readme](./readme/readme.observability.md) |
| AI tracing | `langfuse` / `langfuse-standalone` | optional Langfuse backend for customer-service AI traces; **not** part of `all`/`obs`; `langfuse` requires explicit `postgresql` + `minio`, `langfuse-standalone` auto-selects them (PG/Redis/MinIO reuse existing compose files); starting it does NOT enable app export, see [Langfuse readme](./readme/readme.langfuse.md) |
| Target | `middleware` / `all`(bytedesk), default all | expansion see below |

### all / middleware expansion

| Target keyword | Included images (compose files) | Notes |
| --- | --- | --- |
| `all` (default) | everything in `middleware` + **bytedesk app** (compose-redis + compose-elasticsearch + compose-<db> + compose-<mq> + compose-bytedesk) | full stack: middleware + app image |
| `middleware` | compose-redis + compose-elasticsearch + compose-<db> + compose-<mq> | middleware only, **without** the bytedesk app; for local source development |

Note: redis and elasticsearch are core middleware always included; `<db>` defaults to postgresql (mysql/oracle/kingbase optional), `<mq>` defaults to artemis (rabbitmq optional); extra components (freeswitch, obs, minio, ...) stack on top via keywords.

Stop: `./stop.sh [stop|down] [keywords...]` — the action keyword may appear anywhere; pass the same keywords used at start; `down` removes containers but keeps volumes.

Restart: `./restart.sh [keywords...]` — same keywords as start.sh (plus `app` for the bytedesk app container only), restarts containers directly via `docker restart`; missing containers are skipped. Note: restart does not apply new `.env` changes; re-run `./start.sh` after editing configuration.

## File List

All compose files and their per-component configs (`searxng/`, `grafana/`, `logstash/`, `prometheus.yml`, `ik-plugin-cache/`, `james/`) live in the [`compose/`](./compose/) folder:

| Compose file (in compose/) | Image | Default ports | Details |
| --- | --- | --- | --- |
| compose/compose-redis.yaml | redis | 16379 | — |
| compose/compose-elasticsearch.yaml | elasticsearch:9.4.2 | 19200/19300 | — |
| compose/compose-mysql.yaml | mysql | 13306 | [Database](./readme/readme.database.md) |
| compose/compose-postgresql.yaml | postgres:17 | 15432 | [Database](./readme/readme.database.md) |
| compose/compose-oracle.yaml | gvenzl/oracle-free:23-slim | 11521 | [Database](./readme/readme.database.md) |
| compose/compose-kingbase.yaml | kingbase V9 | 54321 | [Database](./readme/readme.database.md) |
| compose/compose-artemis.yaml | activemq-artemis:2.40.0 | 16161/18161 | [Message queue](./readme/readme.mq.md) |
| compose/compose-rabbitmq.yaml | rabbitmq:4.2.3 | 5673/15673 | [Message queue](./readme/readme.mq.md) |
| compose/compose-bytedesk.yaml | bytedesk app | 9003/9885 | — |
| compose/compose-freeswitch.yaml | bytedesk/freeswitch | 15060/18021 | [FreeSWITCH](./readme/readme.freeswitch.md) |
| compose/compose-mrcp.yaml | bytedesk/mrcp | 11544 | [Call center](./readme/readme.call.md) |
| compose/compose-coturn.yaml | coturn:4.6.3 | 13478 | [WebRTC](./readme/readme.webrtc.md) |
| compose/compose-janus.yaml | bytedesk/janus | 18089/18188 | [WebRTC](./readme/readme.webrtc.md) |
| compose/compose-livekit.yaml | livekit/livekit-server:v1.14.0 | 17880/TCP, 17881/TCP, 17882/UDP | [LiveKit](./readme/readme.livekit.md) |
| compose/compose-asterisk.yaml | andrius/asterisk:stable | 25060/UDP+TCP, 25061/TCP, 127.0.0.1:25038/TCP, 25000-25099/UDP | [Asterisk](./readme/readme.asterisk.md) |
| compose/compose-searxng.yaml | searxng | 18888 | [SearXNG](./readme/readme.searxng.md) |
| compose/compose-neo4j.yaml | neo4j:5.26.30 | 17474/17687 | [Neo4j](./readme/readme.neo4j.md) |
| compose/compose-logstash.yaml | logstash:9.4.2 | 19600 | [Logstash](./readme/readme.logstash.md) |
| compose/compose-kibana.yaml | kibana:9.4.2 | 15601 | [Kibana](./readme/readme.kibana.md) |
| compose/compose-minio.yaml | minio | 19000/19001 | [MinIO](./readme/readme.minio.md) |
| compose/compose-rustfs.yaml | rustfs | 19000/19001 | [RustFS](./readme/readme.rustfs.md) |
| compose/compose-prometheus.yaml | prometheus | 19090 | [Observability](./readme/readme.observability.md) |
| compose/compose-grafana.yaml | grafana | 13000 | [Observability](./readme/readme.observability.md) |
| compose/compose-zipkin.yaml | zipkin | 19411 | [Observability](./readme/readme.observability.md) |
| compose/compose-otelcol.yaml | otel/opentelemetry-collector-contrib | 14317/14318 | [Observability](./readme/readme.observability.md) — OTLP receiver, forwards traces to Zipkin |
| compose/compose-langfuse.yaml | langfuse/langfuse:4 + langfuse-worker:4 + clickhouse-server:26.3 | 13010 (web, loopback) | [Langfuse](./readme/readme.langfuse.md) — web + worker + ClickHouse; PG/Redis/MinIO reuse the existing compose files |
| compose/compose-gotenberg.yaml | gotenberg/gotenberg:8 | internal only (no host port) | File preview conversion sidecar; see [File Preview docs](../../../docs/docs/development/filepreview.md) |
| compose/compose-james.yaml | apache/james:jpa-latest | 10025/10465/10587/10143/10993/10110/10995/18000 | [James mail server](./readme/readme.james.md) |

Other files: `start.sh`/`stop.sh`/`restart.sh` (compose launcher), `watchdog.sh` (app watchdog, see [watchdog guide](./readme/readme.watchdog.md)), `.env` (secrets), `one/` (all-in-one deployment).

## Manual docker compose

To bypass the scripts, run from the `deploy/docker` directory (`--env-file .env` loads the secrets):

```bash
docker compose --env-file .env -p bytedesk \
  -f compose/compose-redis.yaml -f compose/compose-elasticsearch.yaml \
  -f compose/compose-postgresql.yaml -f compose/compose-artemis.yaml \
  -f compose/compose-bytedesk.yaml up -d

# For MySQL: swap the db file and pass the datasource explicitly (compose-bytedesk.yaml's default DSN is postgresql).
# Prefer ./start.sh mysql, which injects SPRING_DATASOURCE_* into .env.app automatically.
docker compose --env-file .env -p bytedesk \
  -f compose/compose-redis.yaml -f compose/compose-elasticsearch.yaml \
  -f compose/compose-mysql.yaml -f compose/compose-artemis.yaml \
  -f compose/compose-bytedesk.yaml up -d
```

Note: relative paths inside the compose files (`./searxng`, `../../freeswitch`, ...) resolve against the `compose/` directory; relative values in `.env` (such as `KINGBASE_LICENSE_FILE`, `MRCP_*_DIR`) do as well. Container names, volume names and network names are unchanged, so existing data carries over seamlessly.

## More

Detailed docs live in [readme/](./readme/): [quickstart](./readme/readme.quickstart.md) · [database](./readme/readme.database.md) · [message queue](./readme/readme.mq.md) · [call center](./readme/readme.call.md) · [FreeSWITCH](./readme/readme.freeswitch.md) · [Asterisk](./readme/readme.asterisk.md) · [WebRTC](./readme/readme.webrtc.md) · [SearXNG](./readme/readme.searxng.md) · [Neo4j](./readme/readme.neo4j.md) · [Logstash](./readme/readme.logstash.md) · [Kibana](./readme/readme.kibana.md) · [MinIO](./readme/readme.minio.md) · [James mail server](./readme/readme.james.md) · [observability](./readme/readme.observability.md) · [Langfuse AI tracing](./readme/readme.langfuse.md) · [watchdog](./readme/readme.watchdog.md) · [env vars](./readme/readme.env.md) · [migration guide](./readme/readme.migration.md)
