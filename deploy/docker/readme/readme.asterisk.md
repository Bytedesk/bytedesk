# Asterisk SIP PBX 部署

Asterisk 是可选的 SIP PBX / 软交换组件，基于社区镜像 [andrius/asterisk](https://hub.docker.com/r/andrius/asterisk)（[GitHub](https://github.com/andrius/asterisk)），仅用于需要独立 SIP 分机注册、中继接入或 AMI/ARI 对接的场景。它**不加入** `all` / `call` / `webrtc` 组合，默认不启动，需显式使用 `asterisk` 关键字；与微语现有 FreeSWITCH（`call` 关键字）相互独立，可同时启用，不会修改微语应用配置。

## 镜像说明

| 项目 | 说明 |
| --- | --- |
| 默认镜像 | `andrius/asterisk:stable`（**浮动标签**；2026-12 实测为 **24.0.0**，不是 22.x；支持 linux/amd64 与 linux/arm64） |
| 其他可选标签 | `latest`（最新 GA 系列）、`22` / `23` / `24`（主版本）、`20-cert` / `22-cert`（官方认证版本）、`22.12.0_debian-trixie`（固定版本，生产推荐）、`alpine`（约 70 MB 的 Alpine 变体） |
| 备用仓库 | `ghcr.io/andrius/asterisk:<tag>`（Docker Hub 访问困难时可改用） |
| 启动方式 | 入口 `/usr/local/bin/entrypoint.sh` 按 `PUID` / `PGID` 调整容器内 `asterisk` 用户并 `chown` 挂载目录，随后由 Asterisk 自身以 `-U asterisk -p` 降权运行 |
| 自带健康检查 | `/usr/local/bin/healthcheck.sh`：进程存活 + `core show version` + PJSIP 模块 + 目录可读，30 秒间隔 |

镜像内 `/etc/asterisk` 已包含完整默认配置（`make samples`，106 个文件）。本仓库**只覆盖** `pjsip.conf`、`rtp.conf`、`extensions.conf`、`manager.conf` 四个文件，其余沿用镜像默认值。

> **请勿把空目录整体挂载到 `/etc/asterisk`**，否则会遮蔽镜像默认配置导致 Asterisk 启动失败。如需覆盖其他文件，按 compose 中的方式逐个挂载。

## 配置与启动

在 `deploy/docker` 目录执行。默认配置无需修改 `.env` 即可启动；可按需在 `.env` 中覆盖以下变量（参考 `.env.example`）：

```dotenv
ASTERISK_IMAGE=andrius/asterisk:stable          # 生产建议固定版本，如 andrius/asterisk:22.12.0_debian-trixie
ASTERISK_PUID=1000                              # 宿主机挂载目录属主，默认与镜像内 asterisk 用户一致（按 id -u / id -g 设置）
ASTERISK_PGID=1000
ASTERISK_SIP_HOST_PORT=25060                    # SIP UDP/TCP 宿主机端口，默认避让 FreeSWITCH 的 15060
ASTERISK_SIP_TLS_HOST_PORT=25061                # SIP TLS
ASTERISK_AMI_BIND_ADDRESS=127.0.0.1             # AMI 仅绑定宿主机回环，请勿直接暴露公网
ASTERISK_AMI_HOST_PORT=25038
ASTERISK_RTP_HOST_PORT_RANGE=25000-25099        # 宿主机侧 RTP 范围
ASTERISK_RTP_PORT_RANGE=10000-10099             # 容器侧 RTP 范围，须与 conf/rtp.conf 一致
ASTERISK_TERMINAL_OPTS=-n                       # -n 关闭日志颜色，便于 docker logs 采集
```

```bash
# 仅启动 Asterisk（不启动数据库、消息队列或微语应用）
docker compose --env-file .env -p bytedesk -f compose/compose-asterisk.yaml up -d

# 与微语栈组合启动（关键字任意组合）
./start.sh asterisk                  # 默认全栈 + Asterisk
./start.sh asterisk middleware       # 中间件 + Asterisk，不启动微语应用
./start.sh asterisk call all         # Asterisk + FreeSWITCH/MRCP 呼叫中心 + 应用

# 重启 / 停止（关键字与启动时一致）
./restart.sh asterisk                # 仅重启 Asterisk；不重新加载 .env
./stop.sh asterisk middleware down   # 与启动时关键字一致；会删除整个组合栈的容器
```

单独停止或删除 Asterisk，不影响同项目的其他容器：

```bash
docker compose --env-file .env -p bytedesk -f compose/compose-asterisk.yaml stop bytedesk-asterisk
docker compose --env-file .env -p bytedesk -f compose/compose-asterisk.yaml rm -sf bytedesk-asterisk
```

修改 `.env` 后需重新执行对应的启动命令以重建容器；`restart.sh` 不会加载新配置。修改 `deploy/asterisk/conf/*.conf` 后，执行 `docker exec asterisk-bytedesk asterisk -rx 'pjsip reload'`（或 `dialplan reload`、`manager reload`）即可热加载，无需重启。

## 验证

```bash
docker inspect --format 'Status={{.State.Status}} Health={{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' asterisk-bytedesk
docker exec asterisk-bytedesk asterisk -rx 'core show version'
docker exec asterisk-bytedesk asterisk -rx 'pjsip show transports'
docker exec asterisk-bytedesk asterisk -rx 'pjsip show endpoints'
docker logs --tail 100 asterisk-bytedesk
```

- 预期：`Health=healthy`，`pjsip show transports` 中 `transport-udp` 状态为 `Running`。
- 用软电话（Linphone / MicroSIP / Zoiper 等）注册分机 **6001–6005**，密码 **123456**（示例值），服务器地址为 `宿主机IP:25060`。
- 拨打 **600** 进入回声测试，拨打 **601** 播放提示音，分机之间可直接互拨（如 6001 拨 6002）。

## 文件与目录

| 路径 | 容器内路径 | 说明 |
| --- | --- | --- |
| [compose/compose-asterisk.yaml](../compose/compose-asterisk.yaml) | — | Compose 定义（服务名 `bytedesk-asterisk`，容器名 `asterisk-bytedesk`） |
| [deploy/asterisk/conf/pjsip.conf](../../asterisk/conf/pjsip.conf) | `/etc/asterisk/pjsip.conf` | SIP 传输、分机模板、示例分机 6001–6005、中继示例 |
| [deploy/asterisk/conf/rtp.conf](../../asterisk/conf/rtp.conf) | `/etc/asterisk/rtp.conf` | RTP 端口范围 10000–10099 |
| [deploy/asterisk/conf/extensions.conf](../../asterisk/conf/extensions.conf) | `/etc/asterisk/extensions.conf` | 拨号计划：`from-internal` 互拨、回声测试、`from-trunk` 入口 |
| [deploy/asterisk/conf/manager.conf](../../asterisk/conf/manager.conf) | `/etc/asterisk/manager.conf` | AMI 账号 `bytedesk`（示例密码 `bytedesk123`，来源限制为回环与内网网段） |
| `deploy/asterisk/data/keys/` | `/var/lib/asterisk/keys` | 证书/密钥（已 gitignore）。**不要把空目录整体挂载到 `/var/lib/asterisk`**：会遮蔽镜像内 `moh/`、`sounds/`、`rest-api/` 等目录，启动时报 `Stasis initialization failed` 退出 |
| `deploy/asterisk/data/moh/` | `/var/lib/asterisk/moh` | 保持音乐（MOH）`.wav` 文件（已 gitignore）。**镜像不包含任何语音文件**（`sounds/`、`moh/` 为空），需要提示音/保持音乐时自行放入 |
| `deploy/asterisk/spool/` | `/var/spool/asterisk` | 录音、语音留言（已 gitignore） |
| `deploy/asterisk/log/` | `/var/log/asterisk` | 日志（已 gitignore） |

运行时目录在首次启动时由 Docker 自动创建，entrypoint 会按 `PUID`/`PGID` 自动 `chown`，无需手动设置权限。

## 端口

| 默认宿主机端口 | 容器端口 | 用途 |
| --- | --- | --- |
| 25060/UDP + 25060/TCP | 5060 | SIP 信令（PJSIP `transport-udp` / `transport-tcp`） |
| 25061/TCP | 5061 | SIP TLS（如需 WSS / WebRTC 可配合 `chan_websocket` 与证书） |
| 127.0.0.1:25038/TCP | 5038 | AMI 管理接口，仅回环可达；跨机调用时改 `ASTERISK_AMI_BIND_ADDRESS` 并用防火墙限制来源 |
| 25000–25099/UDP | 10000–10099 | RTP 语音媒体（1:1 映射，与 `rtp.conf` 保持一致） |

按需在防火墙和云安全组放行 SIP 与 RTP 端口。AMI 端口默认不对公网开放。

## 网络与生产环境

- **Docker bridge 网络**（默认）会做 NAT，SIP 对端在 `Via` / `SDP` 中看到的是容器 IP。SIP 注册成功**不代表**双向音频可用：本仓库默认把容器 `10000-10099` 映射到宿主机 `25000-25099`（异号映射），SDP 中通告的是容器端口，跨主机/公网场景可能单通；联调时请用 `rtp set debug on` 核对 SDP 与实际 RTP 端口，必要时改为同号映射或 host 网络。**跨主机或公网** SIP 场景需编辑 `deploy/asterisk/conf/pjsip.conf`，把 `transport-udp` 的 `external_signaling_address` 与 `external_media_address` 改为宿主机可达 IP 或域名，并保证 RTP 端口范围与 `rtp.conf` 一致。
- **host 网络**（仅 Linux；Docker Desktop for Mac/Windows 视为无操作）：直接占用宿主机 `5060/5061/5038` 与 RTP 端口，无 NAT 问题，适合生产高并发。由于 Compose 中 `network_mode: host` 与 `networks:` / `extra_hosts:` 互斥，host 模式需单独编写 compose 片段（不挂 `bytedesk-network`），或直接运行：

  ```bash
  docker run -d --name asterisk-bytedesk --network host --restart always \
    -e PUID=$(id -u) -e PGID=$(id -g) -e ASTERISK_TERMINAL_OPTS=-n \
    -v "$PWD/../asterisk/conf/pjsip.conf:/etc/asterisk/pjsip.conf:ro" \
    -v "$PWD/../asterisk/conf/rtp.conf:/etc/asterisk/rtp.conf:ro" \
    -v "$PWD/../asterisk/conf/extensions.conf:/etc/asterisk/extensions.conf:ro" \
    -v "$PWD/../asterisk/conf/manager.conf:/etc/asterisk/manager.conf:ro" \
    -v "$PWD/../asterisk/data/keys:/var/lib/asterisk/keys" \
    -v "$PWD/../asterisk/data/moh:/var/lib/asterisk/moh" \
    -v "$PWD/../asterisk/spool:/var/spool/asterisk" \
    -v "$PWD/../asterisk/log:/var/log/asterisk" \
    andrius/asterisk:stable
  ```

  host 模式下请把 `pjsip.conf` 的 `bind` 保持 `0.0.0.0:5060`，并确认宿主机 5060 未被其他 PBX（如同机的 FreeSWITCH 容器端口映射）占用。
- **RTP 范围**：镜像默认 `10000–20000`（1 万个端口），通过 Docker userland-proxy 发布大量 UDP 端口会成为瓶颈，本配置收窄到 100 个（约 50 路并发）；更高并发请改用 host 网络并同步扩大范围。若本机其他容器已发布覆盖 `25000–25099` 的 UDP 段（例如 MRCP 容器的大范围映射），启动会报 `port is already allocated`；用 `ASTERISK_RTP_HOST_PORT_RANGE=27100-27199` 之类的空闲段启动即可（容器侧范围不变，需与 `rtp.conf` 一致）。
- **语音文件**：实测镜像不带 `sounds`/`moh`，`Playback()`/`MusicOnHold()` 在默认状态下会失败；`[bytedesk-acd]` 停靠上下文配置了静默回退，但完整等待链路尚未验收。需要保持音乐时把 `.wav` 放到 `deploy/asterisk/data/moh/`。
- **安全**：
  - `pjsip.conf` 的分机密码、`manager.conf` 的 AMI `secret` 均为示例值，生产环境务必修改。
  - 不要开放匿名 endpoint 接入；中继 endpoint 请通过 `acl` / `contact_acl` 限制来源 IP。
  - AMI 可发起呼叫、执行命令，权限极高；保持仅回环绑定或严格限制来源。
  - Asterisk 配置文件不支持环境变量插值；如需外部化密码，可参考镜像 README 的 `*.conf.template` + `envsubst` 方案（镜像已内置 `envsubst`），自定义 entrypoint 渲染后再链入 `/usr/local/bin/entrypoint.sh`。

## 与微语呼叫中心的关系

- 本仓库现有的 `call` 组合（FreeSWITCH + MRCP）与 Asterisk 是**两套独立**的软交换方案，默认端口已互相避让（FreeSWITCH `15060/15080/18021`，Asterisk `25060/25061/25038/25000–25099`），可同时启动用于对比或并行对接。
- 微语已实现部分 Asterisk 对接代码，但完整呼叫链路尚未验收，当前仅适合隔离环境联调，不应直接用于生产。
- 裸机（Ubuntu + FreePBX）安装方式另见 [deploy/asterisk/readme.md](../../asterisk/readme.md)。

## 常见问题

- **容器反复重启 / 日志提示无法读取配置**：通常是 `/etc/asterisk` 被空目录整体挂载。请只挂载单个配置文件，或把镜像内默认配置复制出来后再挂载。
- **`pjsip show endpoints` 为空 / 分机注册失败**：检查软电话的服务器地址与端口（默认 `宿主机IP:25060`）、传输协议（UDP）、用户名密码（6001–6005 / 123456）。
- **注册成功但无声音（单通）**：bridge 网络下 RTP 未正确到达。确认 `rtp.conf` 与 compose 的 RTP 范围一致、宿主机防火墙放行 UDP 范围；跨主机场景设置 `external_media_address`。
- **`Health=starting` 长时间不变成 healthy**：`docker logs asterisk-bytedesk` 查看是否有模块加载失败；首次启动 `start_period` 为 30 秒，请稍候。
- **端口冲突**：`lsof -iUDP:25060` / `lsof -iUDP:25000-25099` 检查占用；可通过 `.env` 的 `ASTERISK_SIP_HOST_PORT` 等变量调整宿主机端口。

参考：[andrius/asterisk on Docker Hub](https://hub.docker.com/r/andrius/asterisk) · [andrius/asterisk on GitHub](https://github.com/andrius/asterisk) · [Asterisk 官方文档](https://docs.asterisk.org) · [PJSIP 配置参考](https://docs.asterisk.org/Configuration/Channel-Drivers/SIP/chan_pjsip/)

## 接入微语呼叫中心（bytedesk.call.provider=asterisk）

微语后端默认使用 FreeSWITCH；切换为 Asterisk 通过**配置 + 重启应用**完成（不承诺热切换或进行中通话迁移）。

> 以下为隔离环境联调步骤，不代表 Asterisk 呼叫中心已可生产使用；真实话机音频、完整 ACD 及故障恢复仍需验收。`frontend/apps/call` 暂不支持 Asterisk 软电话初始化。

### 原理

- 后端通过 **AMI**（`manager.conf` 中的 `bytedesk` 账号）控制 Asterisk：异步 `Originate` 呼出坐席、`Bridge` 桥接客户与坐席、`Redirect` 保持/转接、`Hangup` 挂断、`MixMonitor` 录音，并订阅 AMI 事件（`NewState(Up)` / `BridgeEnter` / `Hangup` 等）驱动自研 ACD 状态机。
- 外部呼入经 `extensions.conf` 的 `[from-trunk]` 调用后端 **FastAGI**（`agi://bytedesk:4573/acd.agi`）；后端按"上下文 + 被叫号码 → 已启用的呼叫路由（`CallRouteEntity`）"解析出**组织 + 队列**后入队。未映射、路由目标不是队列、或同优先级歧义匹配的呼叫一律拒绝并挂断，**不会落入默认租户**。
- 首期范围：外部 SIP 话机作为坐席终端；浏览器软电话直连 Asterisk、AI 实时语音（AudioSocket）、IVR/留言等 Asterisk 原生能力不在首期。

### 步骤

1. 启动 Asterisk 并加入同一网络（`./start.sh asterisk ...` 已包含 `bytedesk-network`）。
2. 后端配置文件按 profile 拆分：`properties/<profile>/call-pbx.properties`（local/noai/open 已随 jar 打包；**prod 与其他 call-* 配置一样从 jar 外的 `./config/prod/call-pbx.properties` 加载**，可从 `starter/src/main/resources/properties/prod/call-pbx.properties` 复制）。多数设置支持环境变量覆盖，生产推荐通过 `.env` 设置：

   在微语后端 `.env`（或对应环境变量）设置：

   ```dotenv
   BYTEDESK_CALL_PROVIDER=asterisk
   BYTEDESK_CALL_ASTERISK_ENABLED=true
   ASTERISK_AMI_HOST=bytedesk-asterisk   # 容器间用服务名，不要用 127.0.0.1:25038
   ASTERISK_AMI_PORT=5038
   ASTERISK_AMI_USERNAME=bytedesk
   ASTERISK_AMI_PASSWORD=<与 manager.conf 的 secret 一致>
   BYTEDESK_AGI_BIND=0.0.0.0
   BYTEDESK_AGI_PORT=4573
   BYTEDESK_AGI_ADVERTISED_URL=agi://bytedesk:4573/acd.agi
   BYTEDESK_AGI_ALLOWED_NETWORKS=172.16.0.0/12
   ```

   为避免 FreeSWITCH ESL 客户端尝试连接，联调时可把 `properties/<profile>/call-freeswitch.properties` 的 `bytedesk.call.freeswitch.enabled` 设为 `false`。
3. 重启微语应用；确认日志出现 `Call PBX provider = asterisk`、`AMI connected to ...`、`FastAGI server listening on ...`，且 Actuator 健康检查 `asterisk` 为 `UP`。
4. 在管理后台创建 **呼叫路由**：上下文 `from-trunk`、匹配类型 `EXACT`（或 `PREFIX`）、匹配值 = 外部呼入的被叫号码、目标类型 `QUEUE`、目标 = 对应客服队列，并启用/发布。坐席分机用外部话机注册到 `宿主机IP:25060`（示例 6001–6005 / 123456）。
5. 验证：外部话机拨打该号码 → 听到等待（无 MOH 文件时为静默）→ 坐席话机振铃 → 接听后双向通话 → 任一方挂断后坐席释放。管理后台 `call_session`/队列记录应完整。

### 切换回 FreeSWITCH

先停止新呼叫并排空进行中的通话，再设置 `BYTEDESK_CALL_PROVIDER=freeswitch`（并可关闭 `BYTEDESK_CALL_ASTERISK_ENABLED`），重启应用。不要在两个 PBX 之间迁移进行中的通话；旧的 `/api/v1/freeswitch/esl/**` 接口在 Asterisk 模式下不会透明转发到 Asterisk。

### 已知限制

- 已在真实 Asterisk 24.0.0 上通过 Local 通道探测部分 AMI 操作及事件；**未**验证真实 PJSIP 双向音频、异号 RTP 映射、完整 ACD 呼叫、录音/CDR 和故障恢复。
- `andrius/asterisk:stable` 为浮动标签；生产固定版本/digest，并在升级前重跑联调。
