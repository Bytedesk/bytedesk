#!/usr/bin/env bash
# Langfuse 关键字脚本测试（规划 2026-11-30 §6 P4），沿用 start-storage-test.sh 的假 docker 模式：
# 不依赖真实 Docker，仅断言脚本传给 docker 的参数、错误分支与文件选择。
set -euo pipefail

DEPLOY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEST_DIR="$(mktemp -d)"
trap 'rm -rf "${TEST_DIR}"' EXIT
mkdir -p "${TEST_DIR}/compose" "${TEST_DIR}/bin"
cp "${DEPLOY_DIR}/start.sh" "${DEPLOY_DIR}/stop.sh" "${DEPLOY_DIR}/restart.sh" "${TEST_DIR}/"
touch "${TEST_DIR}/.env"
for component in redis elasticsearch postgresql mysql artemis bytedesk minio langfuse \
  prometheus grafana zipkin otelcol; do
  touch "${TEST_DIR}/compose/compose-${component}.yaml"
done

cat > "${TEST_DIR}/bin/docker" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${DOCKER_TEST_LOG}"
EOF
chmod +x "${TEST_DIR}/bin/docker"
export PATH="${TEST_DIR}/bin:${PATH}"
export DOCKER_TEST_LOG="${TEST_DIR}/docker.log"
unset LANGFUSE_SALT LANGFUSE_ENCRYPTION_KEY LANGFUSE_NEXTAUTH_SECRET \
  LANGFUSE_CLICKHOUSE_PASSWORD LANGFUSE_S3_ACCESS_KEY_ID LANGFUSE_S3_SECRET_ACCESS_KEY \
  BYTEDESK_LANGFUSE_ENABLED BYTEDESK_LANGFUSE_CONTENT_ENABLED LANGFUSE_IMAGE_TAG

fail() { echo "FAIL: $*" >&2; exit 1; }
reset_log() { : > "${DOCKER_TEST_LOG}"; }
run_start() { bash "${TEST_DIR}/start.sh" "$@" > "${TEST_DIR}/output.log" 2>&1; }
# 期望失败并返回输出（set -e 下捕获非零退出）
run_start_fail() { set +e; bash "${TEST_DIR}/start.sh" "$@" > "${TEST_DIR}/output.log" 2>&1; rc=$?; set -e; [[ "${rc}" -ne 0 ]] || fail "expected non-zero exit for: $*"; }

# 1) 默认启动（all）不包含 langfuse
reset_log; run_start
grep -Eq 'compose-langfuse' "${DOCKER_TEST_LOG}" && fail "default startup selected langfuse"
# 2) obs / all obs 不包含 langfuse（langfuse 不加入 obs）
reset_log; run_start all obs
grep -Eq 'compose-langfuse' "${DOCKER_TEST_LOG}" && fail "obs includes langfuse"
# 3) 默认 .env.app 不写入 langfuse 开关（不隐式开启导出）
grep -Eq '^BYTEDESK_LANGFUSE' "${TEST_DIR}/.env.app" 2>/dev/null && fail "default startup wrote langfuse export switch"

# 4) langfuse 前置校验：mysql 时报错，不静默切换数据库，不启动任何容器
reset_log; run_start_fail mysql minio langfuse
grep -q 'requires PostgreSQL' "${TEST_DIR}/output.log" || fail "mysql+langfuse missing PostgreSQL error"
grep -Eq 'compose-.*\.yaml' "${DOCKER_TEST_LOG}" && fail "mysql+langfuse started containers before validation"
# 5) langfuse 前置校验：未选 minio 时报错
reset_log; run_start_fail langfuse
grep -q 'requires MinIO' "${TEST_DIR}/output.log" || fail "langfuse without minio missing MinIO error"
# 6) langfuse 与 langfuse-standalone 互斥
reset_log; run_start_fail langfuse langfuse-standalone
grep -q 'mutually exclusive' "${TEST_DIR}/output.log" || fail "langfuse + standalone not rejected"
# 7) 密钥缺失时拒绝启动半配置栈（不自动生成）
reset_log; run_start_fail postgresql minio langfuse
grep -q 'LANGFUSE_SALT' "${TEST_DIR}/output.log" || fail "missing LANGFUSE_SALT not reported"
grep -Eq 'compose-.*\.yaml' "${DOCKER_TEST_LOG}" && fail "started containers despite missing secrets"
grep -Eq 'openssl|rand' "${DOCKER_TEST_LOG}" && fail "script attempted to generate secrets"

# 提供完整密钥后的两种关键字
# 8) langfuse 关键字：加载 compose-langfuse.yaml，包含 minio，派生 DATABASE_URL 指向 bytedesk-postgresql，默认 tag 4
reset_log
LANGFUSE_SALT=s LANGFUSE_ENCRYPTION_KEY=e LANGFUSE_NEXTAUTH_SECRET=n LANGFUSE_CLICKHOUSE_PASSWORD=c LANGFUSE_S3_ACCESS_KEY_ID=a LANGFUSE_S3_SECRET_ACCESS_KEY=s POSTGRES_PASSWORD=pw run_start postgresql minio langfuse
grep -q 'compose-langfuse.yaml' "${DOCKER_TEST_LOG}" || fail "langfuse missing compose-langfuse.yaml"
grep -q 'compose-minio.yaml' "${DOCKER_TEST_LOG}" || fail "langfuse missing compose-minio.yaml"
grep -Eq 'compose-langfuse-deps' "${DOCKER_TEST_LOG}" && fail "langfuse loaded a deps file (should reuse existing storage compose)"
grep -Eq 'compose-(postgresql|redis|minio)\.yaml' "${DOCKER_TEST_LOG}" || fail "langfuse did not reuse existing storage compose files"
grep -Eq 'components_summary=.* langfuse$| langfuse( |$)' "${TEST_DIR}/output.log" || fail "summary missing langfuse"
# 在已有 PG 上创建独立 database 并设 UTC
grep -q 'CREATE DATABASE "langfuse"' "${DOCKER_TEST_LOG}" || fail "did not create langfuse database"
grep -q "SET timezone TO 'UTC'" "${DOCKER_TEST_LOG}" || fail "did not set timezone=UTC"
# 9) 组件启动不改变应用 langfuse 导出开关（不隐式开启导出）
grep -Eq '^BYTEDESK_LANGFUSE_ENABLED=true' "${TEST_DIR}/.env.app" 2>/dev/null && fail "component start implicitly enabled export"

# 10) langfuse-standalone：自动选中 postgresql + minio，不加载 deps 文件，默认镜像 tag 为 4
reset_log
LANGFUSE_SALT=s LANGFUSE_ENCRYPTION_KEY=e LANGFUSE_NEXTAUTH_SECRET=n LANGFUSE_CLICKHOUSE_PASSWORD=c LANGFUSE_S3_ACCESS_KEY_ID=a LANGFUSE_S3_SECRET_ACCESS_KEY=s POSTGRES_PASSWORD=pw run_start langfuse-standalone
grep -q 'compose-langfuse.yaml' "${DOCKER_TEST_LOG}" || fail "standalone missing compose-langfuse.yaml"
grep -q 'compose-postgresql.yaml' "${DOCKER_TEST_LOG}" || fail "standalone did not auto-select postgresql"
grep -q 'compose-minio.yaml' "${DOCKER_TEST_LOG}" || fail "standalone did not auto-select minio"
grep -Eq 'compose-langfuse-deps' "${DOCKER_TEST_LOG}" && fail "standalone loaded a deps file"
grep -q 'langfuse-standalone' "${TEST_DIR}/output.log" || fail "summary missing langfuse-standalone"
# 默认 tag 为 4（compose 文件内 ${LANGFUSE_IMAGE_TAG:-4}，脚本不额外导出 3）
grep -q 'LANGFUSE_IMAGE_TAG=3' "${DOCKER_TEST_LOG}" && fail "default image tag should be 4, not 3"
grep -q 'CREATE DATABASE "langfuse"' "${DOCKER_TEST_LOG}" || fail "standalone did not create langfuse database"
# 11) langfuse-standalone 与 mysql 冲突时报错（Langfuse 仅支持 PostgreSQL）
reset_log
LANGFUSE_SALT=s LANGFUSE_ENCRYPTION_KEY=e LANGFUSE_NEXTAUTH_SECRET=n LANGFUSE_CLICKHOUSE_PASSWORD=c LANGFUSE_S3_ACCESS_KEY_ID=a LANGFUSE_S3_SECRET_ACCESS_KEY=s POSTGRES_PASSWORD=pw run_start_fail mysql langfuse-standalone
grep -q 'requires PostgreSQL' "${TEST_DIR}/output.log" || fail "standalone + mysql not rejected"

# 12) stop.sh langfuse-only：仅 stop Langfuse 容器，不对共享 project 执行 compose down
reset_log
cat > "${TEST_DIR}/bin/docker" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${DOCKER_TEST_LOG}"
# 模拟 3 个复用容器存在（ps 过滤返回非空），其余为空
if [[ "$1" == "ps" ]]; then
  for a in "$@"; do case "${a}" in *langfuse-web*|*langfuse-worker*|*langfuse-clickhouse*) echo "cid";; esac; done
fi
EOF
chmod +x "${TEST_DIR}/bin/docker"
bash "${TEST_DIR}/stop.sh" langfuse-only > "${TEST_DIR}/output.log" 2>&1
grep -Eq '(^| )down( |$)' "${DOCKER_TEST_LOG}" && fail "langfuse-only executed compose down"
grep -q 'stop langfuse-web' "${DOCKER_TEST_LOG}" || fail "langfuse-only did not stop langfuse-web"
grep -q 'stop langfuse-worker' "${DOCKER_TEST_LOG}" || fail "langfuse-only did not stop langfuse-worker"
grep -q 'stop langfuse-clickhouse' "${DOCKER_TEST_LOG}" || fail "langfuse-only did not stop langfuse-clickhouse"
# 仅 3 个 Langfuse 容器被 stop
[[ "$(grep -c '^stop langfuse-' "${DOCKER_TEST_LOG}")" -eq 3 ]] || fail "langfuse-only stopped unexpected container count"
grep -Eq 'stop (bytedesk|redis-bytedesk|minio-bytedesk|postgresql-bytedesk)$' "${DOCKER_TEST_LOG}" && fail "langfuse-only touched non-langfuse container"
# 13) stop.sh langfuse-only 不能与其他组件关键字组合
set +e; bash "${TEST_DIR}/stop.sh" langfuse-only minio > "${TEST_DIR}/output.log" 2>&1; rc=$?; set -e
[[ "${rc}" -ne 0 ]] || fail "langfuse-only + minio not rejected"
# 14) stop.sh langfuse（组合语义）走 compose，包含 langfuse 文件
cat > "${TEST_DIR}/bin/docker" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${DOCKER_TEST_LOG}"
EOF
chmod +x "${TEST_DIR}/bin/docker"
reset_log
bash "${TEST_DIR}/stop.sh" postgresql minio langfuse > "${TEST_DIR}/output.log" 2>&1
grep -q 'compose-langfuse.yaml' "${DOCKER_TEST_LOG}" || fail "stop langfuse missing compose-langfuse.yaml"
grep -Eq ' stop$' "${DOCKER_TEST_LOG}" || fail "stop langfuse did not run compose stop"

# 15) restart.sh langfuse：按依赖顺序定向 3 个容器，clickhouse 在前，web/worker 在后
cat > "${TEST_DIR}/bin/docker" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${DOCKER_TEST_LOG}"
# 所有容器视为存在且重启成功
[[ "$1" == "container" || "$1" == "inspect" ]] && exit 0
exit 0
EOF
chmod +x "${TEST_DIR}/bin/docker"
reset_log
bash "${TEST_DIR}/restart.sh" langfuse > "${TEST_DIR}/output.log" 2>&1
for c in langfuse-clickhouse langfuse-web langfuse-worker; do
  grep -q "restart ${c}" "${DOCKER_TEST_LOG}" || fail "restart langfuse missing ${c}"
done
ch=$(grep -n 'restart langfuse-clickhouse' "${DOCKER_TEST_LOG}" | head -n1 | cut -d: -f1)
ww=$(grep -n 'restart langfuse-web' "${DOCKER_TEST_LOG}" | head -n1 | cut -d: -f1)
[[ "${ch}" -lt "${ww}" ]] || fail "restart order: clickhouse should restart before web"
grep -Eq 'restart (bytedesk|redis-bytedesk|minio-bytedesk)$' "${DOCKER_TEST_LOG}" && fail "restart langfuse touched non-langfuse container"

echo "PASS: langfuse default-isolation, keyword validation, secret gating, storage reuse, isolated stop, ordered restart"
