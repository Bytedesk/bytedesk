# upload

该包负责上传记录管理、多后端文件存储、预览与水印处理，以及上传生命周期接口。

## 实现要点

- 核心模型包括 UploadEntity、UploadRequest、UploadResponse、UploadExcel、UploadFilePreview、UploadStatusEnum、UploadTypeEnum。
- UploadRepository、UploadSpecification、UploadRestController、UploadRestControllerVisitor、UploadRestService 提供持久化、条件过滤、管理端接口、访客上传接口与上传编排能力。
- UploadConfig、UploadSecurityConfig、UploadSecurityLogger 定义运行配置和上传安全行为。
- UploadValidationService 是所有写入路径的唯一校验入口（默认拒绝的扩展名策略、大小、文件签名、带像素上限的图片解码、可选的 fail-closed 病毒扫描）；UploadRestService.store/handleFileUpload、远程 URL 拉取以及 MinIO 端点均委托给它。
- UploadVirusScanner / UploadVirusScanService 提供可选的病毒扫描扩展点；启用后扫描器缺失或异常时拒绝上传，而不是放行。
- UploadRateLimitConfig / UploadRateLimitFilter 对匿名访客上传按 IP 与全局限流，社区版与企业版均生效。
- 对象存储只隔离文件存放位置，不替代上传校验。服务端推导 Content-Type、SSRF 防护的远程拉取与路径约束在 core 统一实施，本地存储与对象存储共用同一策略。
- UploadWatermarkService、UploadInitializer、UploadPermissions、UploadEntityListener、UploadEventListener 与 event 子包负责水印处理、初始化数据、权限元数据以及创建、处理、更新生命周期事件。
- minio、storage 子包提供 S3 兼容对象存储（MinIO / RustFS / AWS S3），社区版与企业版均可用：UploadMinioService 按 BytedeskProperties 懒构建客户端，UploadObjectStorageService 实现 UploadObjectStorage SPI（bytedesk.storage.provider=s3 时由 UploadRestService 路由到对象存储），UploadMinioRestController 提供代理端点（预签名 PUT 直传默认关闭）。
- 腾讯云 COS 与阿里云 OSS 均是 enterprise/core 对同一 UploadObjectStorage SPI 的实现，分别由 `bytedesk.storage.provider=tencent` 和 `aliyun` 路由；密钥读取各自的 thirdparty properties 文件。多个 SPI 实现共存时，UploadRestService 取第一个 `isEnabled()` 为 true 的实现，因此 `provider` 唯一决定后端。
