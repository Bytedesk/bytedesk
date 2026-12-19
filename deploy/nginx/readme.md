# Nginx

- [文档](https://www.weiyuai.cn/docs/zh-CN/docs/deploy/source)

:::tip

- 操作系统：Ubuntu 20.04 LTS
- 服务器最低配置 2 核 4G 内存，推荐配置 4 核 8G 内存。

:::

按以下顺序配置 Nginx；如仅排查问题，可直接查看对应章节。

## 安装

[安装 Nginx](./installation.md#安装)

## 准备

[准备应用文件和客户端地址](./installation.md#准备)

## 替换为ip实例

[使用 IP 地址访问的示例](./installation.md#替换为ip实例)

## nginx.conf

[配置 upstream](./configuration.md#nginxconf)

## sites-available

[站点配置说明](./configuration.md#sites-available)

### weiyuai_cn_80.conf

[HTTP 静态站点](./sites-static.md#weiyuai_cn_80conf)

### weiyuai_cn_443.conf

[HTTPS 静态站点](./sites-static.md#weiyuai_cn_443conf)

### weiyuai_cn_api_80.conf

[HTTP API 和 WebSocket 代理](./sites-api.md#weiyuai_cn_api_80conf)

### weiyuai_cn_api_443.conf

[HTTPS API 和 WebSocket 代理](./sites-api.md#weiyuai_cn_api_443conf)

## 创建软链接

[启用站点配置](./configuration.md#创建软链接)

## 使配置生效

[检查并重新加载配置](./configuration.md#使配置生效)

## 对外开放端口

[端口规划](./security.md#对外开放端口)

### 后端端口限制为本机访问

[本机端口限制、验证和回滚](./security.md#后端端口限制为本机访问)

## TCP 连接数修改（可选）

[连接数与文件描述符设置](./operations.md#tcp-连接数修改可选)

## 常见问题

[日志与故障排查](./operations.md#常见问题)

## 参考

- [letsencrypt](https://letsencrypt.org/)
- [LetsEncrypt 通配符证书](https://www.jianshu.com/p/c5c9d071e395)
- [Ubuntu /etc/security/limits.conf 不生效问题](https://www.cnblogs.com/xiao987334176/p/11008812.html)
