# Nginx 端口与安全

## 对外开放端口

```bash
# 对外开放端口号
http：80
https：443
# 可选，可不对外开放
mysql：3306
redis：6379
# rest api：9003
# websocket：9885
```

### 后端端口限制为本机访问

当 Nginx 和 Java 服务位于同一台 Linux 主机，且 upstream 分别指向 `127.0.0.1:9003` 和 `127.0.0.1:9885` 时，可将这两个 TCP 端口限制为本机访问，避免客户端绕过 Nginx 伪造转发头。公网客户端应使用 Nginx 的 HTTP/HTTPS 入口。规则允许所有本机回环流量，并非仅允许 Nginx 进程。

**实施前**确认没有客户端、监控或其他服务器需要直接访问这两个端口，否则它们会断连。以下示例适用于应用直接监听在主机上的部署；Docker 端口映射、Kubernetes、远程 upstream 或前置 CDN/负载均衡需要根据实际网络和可信代理单独配置，不能直接套用。

当前线上主机已创建 `/etc/systemd/system/bytedesk-local-ports.service`，用于持久化 IPv4 和 IPv6 规则。该服务不修改 Nginx 配置，也不启用 UFW。仓库中没有独立的 service 文件。

需要在其他符合上述条件的主机复现时，先确认目标文件不存在；如已存在，应先检查其内容，不要直接覆盖。然后执行：

```bash
sudo vi /etc/systemd/system/bytedesk-local-ports.service
```

按 `i` 进入编辑模式，粘贴以下完整内容，再按 `Esc` 并输入 `:wq` 保存退出：

```ini
[Unit]
Description=Restrict Bytedesk application ports to local connections
After=network.target ufw.service

[Service]
Type=oneshot
RemainAfterExit=yes
ExecStart=/bin/sh -c '/usr/sbin/iptables -w 10 -C INPUT ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset || /usr/sbin/iptables -w 10 -I INPUT 1 ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset'
ExecStart=/bin/sh -c '/usr/sbin/ip6tables -w 10 -C INPUT ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset || /usr/sbin/ip6tables -w 10 -I INPUT 1 ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset'
ExecStop=/usr/sbin/iptables -w 10 -D INPUT ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset
ExecStop=/usr/sbin/ip6tables -w 10 -D INPUT ! -i lo -p tcp -m multiport --dports 9003,9885 -j REJECT --reject-with tcp-reset

[Install]
WantedBy=multi-user.target
```

确认主机具有 systemd、`iptables` 和 `ip6tables`，并检查现有防火墙规则后启用：

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now bytedesk-local-ports.service
sudo systemctl status bytedesk-local-ports.service --no-pager
sudo iptables -S INPUT
sudo ip6tables -S INPUT
```

确认 IPv4 和 IPv6 的 `INPUT` 链中均有拒绝非 `lo` 接口访问这两个端口的规则。本机验证 `curl http://127.0.0.1:9003/`，从另一台机器分别检查 `9003`、`9885` 无法直连，并验证 HTTPS 与经 Nginx 的 WebSocket 握手仍正常。启用服务表示规则将随服务启动重新添加，不能代替实际重启后的验证。

防火墙管理程序重新加载规则可能改变规则顺序或清除规则，需重新检查并从外网验证。服务启动失败时也应分别检查 IPv4 和 IPv6：其中一条规则可能已经生效，不应仅凭服务状态判断。

如需回滚，执行 `sudo systemctl disable --now bytedesk-local-ports.service`，再检查上述两条规则是否已移除；这会重新允许直接访问，实际访问仍取决于其他防火墙和安全组规则。规则只限制直接访问，**不会阻止黑名单 IP 经 Nginx 新建 WebSocket，也不会断开已建立的连接**。
