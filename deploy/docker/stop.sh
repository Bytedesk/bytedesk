#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_NAME="${PROJECT_NAME:-bytedesk}"

# ============================================================
# 微语 Docker Compose 组合停止脚本（纯关键字驱动）
#
# 用法：./stop.sh [stop|down] [关键字...]
# 动作 stop/down 可在任意位置（stop = 停止容器；down = 删除容器保留数据卷；默认 stop）
# 其余关键字与 start.sh 完全一致，需与启动时传入的关键字相同。
# 数据库默认 postgresql（可选 mysql / oracle / kingbase），消息队列默认 artemis。
#
# Langfuse（规划 2026-11-30 §4.3 / Q3）：
#   langfuse / langfuse-standalone 作为关键字时遵循组合语义（与其余栈一起 stop/down），
#   注意 ./stop.sh langfuse down 会对整个组合栈执行 down，不是"只删除 Langfuse"。
#   langfuse-only 为独立范围：仅 stop / rm Langfuse 容器（web / worker / clickhouse 共 3 个），
#   不停止或删除微语应用及既有中间件（含复用的 PG/Redis/MinIO），保留数据卷；不对共享 project 执行无服务范围的 down。
#
# 示例：
#   ./stop.sh                      # 停止默认栈（等价 ./stop.sh stop all）
#   ./stop.sh down                 # 删除默认栈容器（保留数据卷）
#   ./stop.sh middleware down      # 仅删除中间件容器
#   ./stop.sh call webrtc down     # 删除呼叫中心 + WebRTC 栈
#   ./stop.sh all obs logstash kibana down
#   ./stop.sh langfuse-only        # 仅停止 Langfuse 容器（不影响其他组件）
#   ./stop.sh langfuse-only down   # 仅删除 Langfuse 容器（保留卷）
# ============================================================

# compose 文件统一位于 ./compose/ 目录（一镜像一文件），与 start.sh 保持一致
COMPOSE_DIR="${SCRIPT_DIR}/compose"

MODE=""

set_mode() {
  if [[ -n "${MODE}" ]]; then
    echo "[ERROR] Conflicting actions: '${MODE}' and '$1'."
    exit 1
  fi
  MODE="$1"
}

DB=""
MQ=""
ENABLE_FREESWITCH=false
ENABLE_MRCP=false
ENABLE_COTURN=false
ENABLE_JANUS=false
ENABLE_LIVEKIT=false
ENABLE_ASTERISK=false
ENABLE_SEARXNG=false
ENABLE_NEO4J=false
ENABLE_LOGSTASH=false
ENABLE_KIBANA=false
ENABLE_MINIO=false
ENABLE_RUSTFS=false
ENABLE_PROMETHEUS=false
ENABLE_GRAFANA=false
ENABLE_ZIPKIN=false
ENABLE_OTELCOL=false
ENABLE_GOTENBERG=false
ENABLE_JAMES=false
ENABLE_LANGFUSE=false
ENABLE_LANGFUSE_STANDALONE=false
LANGFUSE_ONLY=false
TARGET=""

set_db() {
  if [[ -n "${DB}" ]]; then
    echo "[ERROR] Duplicate db keyword: '${DB}' and '$1'. Pick exactly one."
    exit 1
  fi
  DB="$1"
}

set_mq() {
  if [[ -n "${MQ}" ]]; then
    echo "[ERROR] Duplicate mq keyword: '${MQ}' and '$1'. Pick exactly one."
    exit 1
  fi
  MQ="$1"
}

set_target() {
  if [[ -n "${TARGET}" ]]; then
    echo "[ERROR] Conflicting target keywords: '${TARGET}' and '$1'."
    exit 1
  fi
  TARGET="$1"
}

for arg in "$@"; do
  case "${arg}" in
    stop|down) set_mode "${arg}" ;;
    postgresql|pg) set_db postgresql ;;
    mysql) set_db mysql ;;
    oracle) set_db oracle ;;
    kingbase|kingbase9) set_db kingbase ;;
    artemis) set_mq artemis ;;
    rabbitmq) set_mq rabbitmq ;;
    freeswitch) ENABLE_FREESWITCH=true ;;
    mrcp) ENABLE_MRCP=true ;;
    coturn) ENABLE_COTURN=true ;;
    janus) ENABLE_JANUS=true ;;
    livekit) ENABLE_LIVEKIT=true ;;
    asterisk) ENABLE_ASTERISK=true ;;
    searxng|search) ENABLE_SEARXNG=true ;;
    neo4j) ENABLE_NEO4J=true ;;
    logstash) ENABLE_LOGSTASH=true ;;
    kibana) ENABLE_KIBANA=true ;;
    minio) ENABLE_MINIO=true ;;
    rustfs) ENABLE_RUSTFS=true ;;
    prometheus) ENABLE_PROMETHEUS=true ;;
    grafana) ENABLE_GRAFANA=true ;;
    zipkin) ENABLE_ZIPKIN=true ;;
    otelcol|opentelemetry) ENABLE_OTELCOL=true ;;
    gotenberg) ENABLE_GOTENBERG=true ;;
    james) ENABLE_JAMES=true ;;
    langfuse) ENABLE_LANGFUSE=true ;;
    langfuse-standalone) ENABLE_LANGFUSE_STANDALONE=true ;;
    langfuse-only) LANGFUSE_ONLY=true ;;
    call)
      ENABLE_FREESWITCH=true
      ENABLE_MRCP=true
      ;;
    webrtc)
      ENABLE_COTURN=true
      ENABLE_JANUS=true
      ;;
    obs|observability)
      ENABLE_PROMETHEUS=true
      ENABLE_GRAFANA=true
      ENABLE_ZIPKIN=true
      ENABLE_OTELCOL=true
      ;;
    middleware) set_target middleware ;;
    all|bytedesk|app) set_target all ;;
    -h|--help|help)
      sed -n '10,28p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "[ERROR] Unknown keyword: '${arg}'"
      echo "Allowed: stop|down postgresql|pg|mysql|oracle|kingbase|kingbase9 artemis|rabbitmq"
      echo "        freeswitch mrcp coturn janus livekit asterisk searxng|search neo4j logstash kibana minio rustfs prometheus grafana zipkin otelcol gotenberg"
      echo "        james call webrtc obs langfuse langfuse-standalone langfuse-only middleware all"
      exit 1
      ;;
  esac
done

# 默认值与归一化（与 start.sh 一致）
MODE="${MODE:-stop}"
DB="${DB:-postgresql}"
MQ="${MQ:-artemis}"
TARGET="${TARGET:-all}"

# ============================================================
# Langfuse 独立停止范围（langfuse-only）
# 仅针对 Langfuse 服务执行 service 级 stop / rm，绝不对共享 project 执行无服务范围的 down。
# 仅 3 个 Langfuse 容器（web / worker / clickhouse）；PG/Redis/MinIO 为复用的业务存储，不受影响。
# 按当前存在的容器操作，不存在则跳过。
# ============================================================
if [[ "${LANGFUSE_ONLY}" == true ]]; then
  if [[ ${ENABLE_FREESWITCH} == true || ${ENABLE_MRCP} == true || ${ENABLE_COTURN} == true || ${ENABLE_JANUS} == true || ${ENABLE_LIVEKIT} == true || ${ENABLE_ASTERISK} == true \
        || ${ENABLE_SEARXNG} == true || ${ENABLE_NEO4J} == true || ${ENABLE_LOGSTASH} == true || ${ENABLE_KIBANA} == true \
        || ${ENABLE_MINIO} == true || ${ENABLE_RUSTFS} == true || ${ENABLE_PROMETHEUS} == true || ${ENABLE_GRAFANA} == true \
        || ${ENABLE_ZIPKIN} == true || ${ENABLE_OTELCOL} == true || ${ENABLE_GOTENBERG} == true || ${ENABLE_JAMES} == true \
        || ${ENABLE_LANGFUSE} == true || ${ENABLE_LANGFUSE_STANDALONE} == true ]]; then
    echo "[ERROR] langfuse-only cannot be combined with other component keywords."
    exit 1
  fi
  ENV_FILE_ARGS=()
  [[ -f "${SCRIPT_DIR}/.env" ]] && ENV_FILE_ARGS+=( --env-file "${SCRIPT_DIR}/.env" )
  [[ -f "${SCRIPT_DIR}/.env.app" ]] && ENV_FILE_ARGS+=( --env-file "${SCRIPT_DIR}/.env.app" )

  LANGFUSE_SERVICES=(langfuse-web langfuse-worker langfuse-clickhouse)
  echo "[INFO] ${MODE} langfuse-only services (project=${PROJECT_NAME}); other components untouched"
  stopped=0
  for svc in "${LANGFUSE_SERVICES[@]}"; do
    # 仅对当前 project 中实际存在的容器操作；不存在则跳过
    if [[ "$(docker ps -a --filter "label=com.docker.compose.project=${PROJECT_NAME}" --filter "label=com.docker.compose.service=${svc}" -q | head -n1)" == "" ]]; then
      continue
    fi
    if [[ "${MODE}" == "stop" ]]; then
      docker stop "${svc}" >/dev/null 2>&1 && echo "[INFO] stopped ${svc}" && stopped=$((stopped + 1))
    else
      docker rm -f "${svc}" >/dev/null 2>&1 && echo "[INFO] removed ${svc}" && stopped=$((stopped + 1))
    fi
  done
  echo "[INFO] Done. (${stopped} Langfuse container(s) ${MODE}; data volumes preserved)"
  exit 0
fi

# langfuse / langfuse-standalone 互斥（与 start.sh 一致）
if [[ "${ENABLE_LANGFUSE}" == true && "${ENABLE_LANGFUSE_STANDALONE}" == true ]]; then
  echo "[ERROR] langfuse and langfuse-standalone are mutually exclusive; pick one."
  exit 1
fi

# ============================================================
# 组装 compose 文件列表（与 start.sh 相同规则）
# ============================================================
compose_files=()

add_file() {
  local file="${COMPOSE_DIR}/$1"
  if [[ ! -f "${file}" ]]; then
    echo "[ERROR] Missing compose file: ${file}"
    exit 1
  fi
  compose_files+=( -f "${file}" )
}

add_file compose-redis.yaml
add_file compose-elasticsearch.yaml
add_file "compose-${DB}.yaml"
add_file "compose-${MQ}.yaml"
[[ "${ENABLE_FREESWITCH}" == true ]] && add_file compose-freeswitch.yaml
[[ "${ENABLE_MRCP}" == true ]] && add_file compose-mrcp.yaml
[[ "${ENABLE_COTURN}" == true ]] && add_file compose-coturn.yaml
[[ "${ENABLE_JANUS}" == true ]] && add_file compose-janus.yaml
[[ "${ENABLE_LIVEKIT}" == true ]] && add_file compose-livekit.yaml
[[ "${ENABLE_ASTERISK}" == true ]] && add_file compose-asterisk.yaml
[[ "${ENABLE_SEARXNG}" == true ]] && add_file compose-searxng.yaml
[[ "${ENABLE_NEO4J}" == true ]] && add_file compose-neo4j.yaml
[[ "${ENABLE_LOGSTASH}" == true ]] && add_file compose-logstash.yaml
[[ "${ENABLE_KIBANA}" == true ]] && add_file compose-kibana.yaml
[[ "${ENABLE_MINIO}" == true ]] && add_file compose-minio.yaml
[[ "${ENABLE_RUSTFS}" == true ]] && add_file compose-rustfs.yaml
[[ "${ENABLE_PROMETHEUS}" == true ]] && add_file compose-prometheus.yaml
[[ "${ENABLE_GRAFANA}" == true ]] && add_file compose-grafana.yaml
[[ "${ENABLE_ZIPKIN}" == true ]] && add_file compose-zipkin.yaml
[[ "${ENABLE_OTELCOL}" == true ]] && add_file compose-otelcol.yaml
[[ "${ENABLE_GOTENBERG}" == true ]] && add_file compose-gotenberg.yaml
[[ "${ENABLE_JAMES}" == true ]] && add_file compose-james.yaml
[[ "${ENABLE_LANGFUSE}" == true || "${ENABLE_LANGFUSE_STANDALONE}" == true ]] && add_file compose-langfuse.yaml

# TARGET=all（默认）时包含应用文件，保证 down 能一并删除应用容器
APP_FILE="${COMPOSE_DIR}/compose-bytedesk.yaml"
if [[ "${TARGET}" == "all" ]]; then
  if [[ ! -f "${APP_FILE}" ]]; then
    echo "[ERROR] Missing compose file: ${APP_FILE}"
    exit 1
  fi
  compose_files+=( -f "${APP_FILE}" )
fi

ENV_FILE_ARGS=()
if [[ -f "${SCRIPT_DIR}/.env" ]]; then
  ENV_FILE_ARGS+=( --env-file "${SCRIPT_DIR}/.env" )
fi
if [[ -f "${SCRIPT_DIR}/.env.app" ]]; then
  ENV_FILE_ARGS+=( --env-file "${SCRIPT_DIR}/.env.app" )
fi

components_summary=""
[[ "${ENABLE_FREESWITCH}" == true ]] && components_summary="${components_summary} freeswitch"
[[ "${ENABLE_MRCP}" == true ]] && components_summary="${components_summary} mrcp"
[[ "${ENABLE_COTURN}" == true ]] && components_summary="${components_summary} coturn"
[[ "${ENABLE_JANUS}" == true ]] && components_summary="${components_summary} janus"
[[ "${ENABLE_LIVEKIT}" == true ]] && components_summary="${components_summary} livekit"
[[ "${ENABLE_ASTERISK}" == true ]] && components_summary="${components_summary} asterisk"
[[ "${ENABLE_SEARXNG}" == true ]] && components_summary="${components_summary} searxng"
[[ "${ENABLE_NEO4J}" == true ]] && components_summary="${components_summary} neo4j"
[[ "${ENABLE_LOGSTASH}" == true ]] && components_summary="${components_summary} logstash"
[[ "${ENABLE_KIBANA}" == true ]] && components_summary="${components_summary} kibana"
[[ "${ENABLE_MINIO}" == true ]] && components_summary="${components_summary} minio"
[[ "${ENABLE_RUSTFS}" == true ]] && components_summary="${components_summary} rustfs"
[[ "${ENABLE_PROMETHEUS}" == true ]] && components_summary="${components_summary} prometheus"
[[ "${ENABLE_GRAFANA}" == true ]] && components_summary="${components_summary} grafana"
[[ "${ENABLE_ZIPKIN}" == true ]] && components_summary="${components_summary} zipkin"
[[ "${ENABLE_OTELCOL}" == true ]] && components_summary="${components_summary} otelcol"
[[ "${ENABLE_GOTENBERG}" == true ]] && components_summary="${components_summary} gotenberg"
[[ "${ENABLE_JAMES}" == true ]] && components_summary="${components_summary} james"
[[ "${ENABLE_LANGFUSE}" == true ]] && components_summary="${components_summary} langfuse"
[[ "${ENABLE_LANGFUSE_STANDALONE}" == true ]] && components_summary="${components_summary} langfuse-standalone"

echo "[INFO] ${MODE} stack: db=${DB}, mq=${MQ}, target=${TARGET}, project=${PROJECT_NAME},${components_summary:- no extra components}"

if [[ "${MODE}" == "stop" ]]; then
  docker compose \
    "${ENV_FILE_ARGS[@]}" \
    -p "${PROJECT_NAME}" \
    "${compose_files[@]}" \
    stop
else
  docker compose \
    "${ENV_FILE_ARGS[@]}" \
    -p "${PROJECT_NAME}" \
    "${compose_files[@]}" \
    down
fi

echo "[INFO] Done."
