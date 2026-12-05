# minio（S3 兼容对象存储：MinIO / RustFS，社区版可用）

本包让微语把图片、语音、视频、文件等上传内容保存到 S3 兼容对象存储，而不是应用服务器本地磁盘。
在 `upload.properties` 中设置 `bytedesk.storage.provider=s3`，统一上传接口（`/api/v1/upload` 等）
即切换到对象存储。对使用者来说操作完全一样——照常发送图片和文件即可。

> 与企业版的腾讯云 COS 不同：本包属 `modules/core`，**社区版、企业版、平台版均可使用**，无需额外授权。
> 完整操作步骤见文档站「开发指南 → 对象存储（MinIO）」与「RustFS 对象存储」。

## 支持的后端

| 后端 | 说明 | 许可 |
| --- | --- | --- |
| [RustFS](https://github.com/rustfs/rustfs) | Rust 实现，S3 全兼容，新部署推荐 | Apache 2.0 |
| [MinIO](https://github.com/minio/minio) | 仓库已归档并转向闭源/AGPL，存量部署可继续使用 | AGPL |

两者在微语中**完全等价**：上传链路、配置方式、API 接口全部一致，仅 `endpoint` 与凭据不同。
同端口布局（API 9000 / Console 19001 宿主映射），**不可同时启动**。

## 启用步骤

### 第一步：启动存储服务

```bash
cd deploy/docker
./start.sh all minio      # 或 rustfs
# 仅启动组件：./start.sh middleware minio
```

仅启动组件不会切换应用存储，还需下面两步。

### 第二步：配置连接（任选一种方式）

**方式 A：配置文件**（`starter/src/main/resources/properties/<profile>/upload.properties`）

```properties
bytedesk.storage.endpoint=http://127.0.0.1:19000
bytedesk.storage.access-key=minioadmin
bytedesk.storage.secret-key=minioadmin123
bytedesk.storage.bucket-name=bytedesk
```

**方式 B：Docker 环境变量**（`deploy/docker/.env`）

```dotenv
BYTEDESK_STORAGE_ENDPOINT=http://bytedesk-minio:9000
BYTEDESK_STORAGE_ACCESS_KEY=minioadmin
BYTEDESK_STORAGE_SECRET_KEY=minioadmin123
BYTEDESK_STORAGE_BUCKET_NAME=bytedesk
```

> Docker 部署时 `endpoint` 用容器内服务名（`bytedesk-minio:9000` / `bytedesk-rustfs:9000`）；
> 源码本地运行用宿主机地址（`127.0.0.1:19000`）。应用侧密钥须与服务侧**完全一致**，不会自动继承。

### 第三步：切换存储

```properties
bytedesk.storage.provider=s3
```

### 第四步：重启微语（仅配置文件方式需要）

启动日志出现「MinIO 初始化完成，存储桶: bytedesk，策略: 公开读取」即为成功。

## 通过 SuperDisk 后台切换（无需重启）

与腾讯云 COS 不同，**S3 的全部存储配置都可在后台修改并立即生效**：

SuperDisk → 系统配置 → 对象存储，可配置 8 项：存储类型、endpoint、访问密钥、私有密钥、
存储桶名称、区域、是否 HTTPS、是否公开读。保存后 `SystemConfigUploadApplier` 写入
`BytedeskProperties`，`UploadMinioService` 按配置签名（endpoint/accessKey/secretKey/bucket）
懒重建客户端，**无需重启**。切回本地同样把存储类型改为 `local` 即可。

后台**填写了非空值的项**优先于配置文件，留空的项仍沿用配置文件值。

> 切换不会自动迁移历史文件：新上传写入新后端，旧文件留在原处，需保持原服务在线才能访问。

## 配置项

| 配置键 | 说明 | 默认值 |
| --- | --- | --- |
| `bytedesk.storage.provider` | **唯一路由开关**：`local` 本地磁盘 / `s3` 对象存储 | `local` |
| `bytedesk.storage.endpoint` | S3 API 地址 | `http://127.0.0.1:19000` |
| `bytedesk.storage.access-key` | 访问密钥 | 留空，须显式配置 |
| `bytedesk.storage.secret-key` | 私有密钥 | 留空，须显式配置 |
| `bytedesk.storage.bucket-name` | 存储桶名称，首次使用时自动创建 | `bytedesk` |
| `bytedesk.storage.region` | 区域标识 | `us-east-1` |
| `bytedesk.storage.secure` | 是否使用 HTTPS | `false` |
| `bytedesk.storage.public-read` | 是否对桶设置公开读策略并使用直链 | `true` |
| `bytedesk.storage.presigned-expiry-days` | 预签名 URL 有效期（天），上限 7 | `7` |
| `bytedesk.storage.presigned-put-enabled` | 预签名 PUT 直传，默认关闭 | `false` |

**私有桶模式**：设 `public-read=false` 可跳过公开读策略，文件 URL 改用预签名直链（最长 7 天），
适配不支持 PutBucketPolicy 的后端。注意预签名过期后历史消息中的直链会失效。

## 路由规则

- 多个 `UploadObjectStorage` 实现共存时（本包的 S3 + 企业版腾讯云 COS），`UploadRestService`
  取**第一个 `isEnabled()` 为 true** 的实现，因此 `provider` 唯一决定后端
- 对象键由服务端生成：`{folder}/{yyyyMMddHHmmss}_{safeFileName}`，`folder` 按文件类型分目录
  （`images` / `audios` / `videos` / `documents` / `archives` / `others`）
- `Content-Type` 由服务端推导，不信任客户端提交的值
- 文件校验（扩展名策略、大小、签名、病毒扫描）复用 `UploadRestService` 同一套策略，
  本地存储与对象存储行为一致
- `tryLoad` 仅识别命中 `{endpoint}/{bucket}/` 前缀的直链

## 代码结构

| 类 | 职责 |
| --- | --- |
| `UploadObjectStorageService`（storage 子包） | 实现 `UploadObjectStorage` SPI：`upload` / `tryLoad` / `download`，统一上传入口的路由目标 |
| `UploadMinioService` | S3 客户端封装：按配置签名懒重建；上传、下载、删除、存在性检查、预签名 URL、自动建桶与公读策略 |
| `UploadMinioRestController` | `/api/v1/minio/**` 代理端点：`upload`、`upload/url`、`delete`、`exists`、`download-url`、`upload-url` 及按类型上传 |
| `S3StorageEnabledCondition` | 启动期 `provider=s3` 静态判定，仅用于 `UploadMinioRestController` 等需启动期确定的场景 |

## 安全注意

- **预签名 PUT 直传默认关闭**（`presigned-put-enabled=false`）：签名有效期内客户端可绕过服务端
  校验/病毒扫描/审计直接写对象，确需启用必须配合私有隔离区与服务端上传后校验
- `/api/v1/minio/upload/url` 会从远程 URL 拉取文件，已接入 core SSRF 校验（仅公网 http/https）、
  连接/读取超时与字节上限
- `download-url` / `objectPath` 类端点在生产环境应按组织/记录权限约束调用方，避免仅凭登录即可签发任意对象
- 默认桶策略为**公开读取**（知道链接即可查看），有保密要求请设 `public-read=false`

## 官方文档

- [RustFS](https://github.com/rustfs/rustfs) / [MinIO 官方文档](https://docs.min.io)
