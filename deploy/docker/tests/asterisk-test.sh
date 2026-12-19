#!/usr/bin/env bash
set -euo pipefail

# Verifies the asterisk keyword is opt-in and start/stop/restart select the expected compose file / container.
# Uses a stub docker (same approach as livekit-test.sh); never touches a real Docker daemon.

DEPLOY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEST_DIR="$(mktemp -d)"
trap 'rm -f "${TEST_DIR}/bin/docker" "${TEST_DIR}/compose/"*.yaml "${TEST_DIR}/start.sh" "${TEST_DIR}/stop.sh" "${TEST_DIR}/restart.sh" "${TEST_DIR}/.env" "${TEST_DIR}/.env.app" "${TEST_DIR}/docker.log" "${TEST_DIR}/output.log"; rmdir "${TEST_DIR}/bin" "${TEST_DIR}/compose" "${TEST_DIR}"' EXIT
mkdir -p "${TEST_DIR}/compose" "${TEST_DIR}/bin"
cp "${DEPLOY_DIR}/start.sh" "${DEPLOY_DIR}/stop.sh" "${DEPLOY_DIR}/restart.sh" "${TEST_DIR}/"
touch "${TEST_DIR}/.env"
for component in redis elasticsearch postgresql artemis bytedesk freeswitch mrcp coturn janus livekit asterisk; do
  touch "${TEST_DIR}/compose/compose-${component}.yaml"
done

cat > "${TEST_DIR}/bin/docker" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${DOCKER_TEST_LOG}"
if [[ "$1" == "inspect" ]]; then echo running; fi
EOF
chmod +x "${TEST_DIR}/bin/docker"
export PATH="${TEST_DIR}/bin:${PATH}"
export DOCKER_TEST_LOG="${TEST_DIR}/docker.log"

# 1) default stack must not enable Asterisk
bash "${TEST_DIR}/start.sh" > "${TEST_DIR}/output.log"
if grep -q 'compose-asterisk.yaml' "${DOCKER_TEST_LOG}"; then
  echo "FAIL: default stack enabled Asterisk" >&2
  exit 1
fi

# 2) call combo (FreeSWITCH + MRCP) must not pull Asterisk in
: > "${DOCKER_TEST_LOG}"
bash "${TEST_DIR}/start.sh" call middleware > "${TEST_DIR}/output.log"
grep -q 'compose-freeswitch.yaml' "${DOCKER_TEST_LOG}"
if grep -q 'compose-asterisk.yaml' "${DOCKER_TEST_LOG}"; then
  echo "FAIL: call combo enabled Asterisk" >&2
  exit 1
fi

# 3) explicit asterisk keyword selects the compose file; stop with the same keywords passes it to down
: > "${DOCKER_TEST_LOG}"
bash "${TEST_DIR}/start.sh" asterisk middleware > "${TEST_DIR}/output.log"
grep -q 'compose-asterisk.yaml' "${DOCKER_TEST_LOG}"
grep -q 'Starting stack:.*asterisk' "${TEST_DIR}/output.log"
bash "${TEST_DIR}/stop.sh" asterisk middleware down > "${TEST_DIR}/output.log"
grep -q 'compose-asterisk.yaml.*down' "${DOCKER_TEST_LOG}"

# 4) restart targets the container directly; langfuse-only rejects asterisk
: > "${DOCKER_TEST_LOG}"
bash "${TEST_DIR}/restart.sh" asterisk > "${TEST_DIR}/output.log"
grep -q '^restart asterisk-bytedesk$' "${DOCKER_TEST_LOG}"
if bash "${TEST_DIR}/stop.sh" langfuse-only asterisk > "${TEST_DIR}/output.log" 2>&1; then
  echo "FAIL: langfuse-only accepted asterisk" >&2
  exit 1
fi
echo "PASS: Asterisk is opt-in and start/stop/restart select the expected service"
