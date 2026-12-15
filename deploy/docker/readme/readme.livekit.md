# LiveKit Server 部署

LiveKit 是可选的 WebRTC SFU；本配置只部署单节点 LiveKit Server，不会修改微语配置，也不替换现有 `webrtc`（coturn + janus）。录制、推流、SIP 和 Agents 是独立服务，本配置未部署。

## 配置与启动

在 `deploy/docker` 目录，先在 `.env` 中配置以下变量（可参考 `.env.example`）。API key 和 secret 使用字母、数字、下划线或连字符；secret 至少 32 个字符，必须随机生成，不能提交仓库：

```bash
# 将命令的输出分别填入 .env，勿使用示例密码。
openssl rand -hex 16  # API key
openssl rand -hex 32  # API secret
```

```dotenv
LIVEKIT_API_KEY=填入生成的key
LIVEKIT_API_SECRET=填入生成的secret
LIVEKIT_NODE_IP=填入客户端可访问的服务器IP
# 可按需覆盖默认端口；RTC TCP/UDP 端口须同时用于宿主机映射和 LiveKit 配置。
LIVEKIT_SIGNAL_HOST_PORT=17880
LIVEKIT_RTC_TCP_PORT=17881
LIVEKIT_RTC_UDP_PORT=17882
```

`LIVEKIT_NODE_IP` 是 LiveKit 向客户端公布的媒体地址，不是域名或容器 IP。本机测试可填 `127.0.0.1`；局域网客户端填宿主机局域网 IP；公网客户端填服务器公网 IP。NAT、Docker Desktop、VPN 或多网卡环境中需确认该地址及下述媒体端口确实可从客户端访问。RTC TCP/UDP 端口需要与宿主机映射一致，因为 LiveKit 会将它们公布给客户端；信令端口则可使用独立的宿主机端口映射。仅能访问信令端口不代表音视频可用。

**仅启动 LiveKit**（不会启动数据库或微语应用）：

```bash
docker compose --env-file .env -p bytedesk -f compose/compose-livekit.yaml up -d
docker logs -f livekit-bytedesk
curl -fsS http://127.0.0.1:17880/
```

如与微语栈一起启动，使用现有关键字组合：

```bash
./start.sh livekit             # 默认全栈 + LiveKit
./start.sh livekit middleware  # 中间件 + LiveKit，不启动微语应用
./restart.sh livekit           # 仅重启 LiveKit；不重新加载配置
./stop.sh livekit middleware down  # 与启动时关键字一致；会删除整个组合栈的容器
```

单独停止或删除 LiveKit，不影响同项目的其他容器：

```bash
docker compose --env-file .env -p bytedesk -f compose/compose-livekit.yaml stop bytedesk-livekit
docker compose --env-file .env -p bytedesk -f compose/compose-livekit.yaml rm -sf bytedesk-livekit
```

修改 `.env` 后重新执行对应的启动命令以重建容器；`restart.sh` 不会加载新配置。独立操作时也需保留 LiveKit 密钥、节点 IP 和端口配置，以便 Compose 正确解析服务。

## 网络和生产环境

| 默认端口 | 用途 |
| --- | --- |
| 17880/TCP（容器端口 7880） | HTTP API 和 WebSocket 信令；生产环境放在支持 WebSocket 的 HTTPS 反向代理后，使用可信证书和 `wss://` |
| 17881/TCP | WebRTC ICE/TCP 回退，直接暴露给客户端，不经过 HTTP 反向代理 |
| 17882/UDP | WebRTC ICE/UDP mux，直接暴露给客户端 |

按需在防火墙和云安全组开放端口。此配置未启用 TURN：在严格防火墙下可能需要另行配置 LiveKit 内置 TURN/TLS、独立 TURN 服务器及证书；仓库现有 coturn **不会自动接入** LiveKit。LiveKit 官方建议生产 Docker 环境使用 host 网络以优化性能；当前 bridge + 单 UDP 端口旨在简化部署，高负载时应依据官方文档调整网络、UDP 端口和容量，并同步修改防火墙。

单节点无需 Redis；多节点部署需配置共享 Redis、节点发现和负载均衡，此处没有自动接入微语 Redis。客户端连接地址为 `ws://<服务器IP>:17880`（仅测试）或代理后的 `wss://<域名>`；若修改信令宿主机端口，客户端连接地址也需相应修改。后端使用 API key/secret 签发带 room/identity 权限的短期访问令牌，**不要将 secret 放入前端**。目前这里只提供服务端部署，微语令牌签发和客户端接入尚未实现。

信令健康检查只验证 HTTP 服务。实际验收还应使用 LiveKit 客户端以两个不同 identity 加入同一房间，验证双向音视频和 UDP/TCP 连通性。

参考：[自托管部署](https://docs.livekit.io/transport/self-hosting/deployment/) · [端口与防火墙](https://docs.livekit.io/transport/self-hosting/ports-firewall/) · [本地运行](https://docs.livekit.io/transport/self-hosting/local/)
