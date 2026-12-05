# upload

This package manages upload records, multi-backend file storage, preview and watermark processing, and upload lifecycle APIs.

## Implementation Notes

- Core models include UploadEntity, UploadRequest, UploadResponse, UploadExcel, UploadFilePreview, UploadStatusEnum, and UploadTypeEnum.
- UploadRepository, UploadSpecification, UploadRestController, UploadRestControllerVisitor, and UploadRestService provide persistence, filtering, admin endpoints, visitor upload endpoints, and upload orchestration.
- UploadConfig, UploadSecurityConfig, and UploadSecurityLogger define runtime configuration and upload security behavior.
- UploadValidationService is the single validation entry for every write path (extension policy with deny-by-default, size, file signature, image decoding with pixel limit, optional fail-closed virus scanning); UploadRestService.store/handleFileUpload, remote URL fetch and the MinIO endpoints all delegate to it.
- UploadVirusScanner / UploadVirusScanService provide the optional antivirus hook; when enabled, a missing or failing scanner rejects the upload instead of allowing it.
- UploadRateLimitConfig / UploadRateLimitFilter apply per-IP and global rate limiting to anonymous visitor uploads in both community and enterprise builds.
- Object storage only isolates where files live; it does not replace upload validation. Server-derived Content-Type, SSRF-guarded remote fetch and path containment are enforced in core so both local and object storage share the same policy.
- UploadWatermarkService, UploadInitializer, UploadPermissions, UploadEntityListener, UploadEventListener, and the event subpackage cover watermark processing, bootstrap data, permission metadata, and create, process, update lifecycle events.
- The minio and storage subpackages provide S3-compatible object storage (MinIO / RustFS / AWS S3) for both community and enterprise builds: UploadMinioService builds the client lazily from BytedeskProperties, UploadObjectStorageService implements the UploadObjectStorage SPI that UploadRestService routes to when bytedesk.storage.provider=s3, and UploadMinioRestController exposes the proxy endpoints (presigned PUT is disabled by default).
- Tencent Cloud COS and Alibaba Cloud OSS are enterprise/core implementations of the same UploadObjectStorage SPI, routed by `bytedesk.storage.provider=tencent` and `aliyun`; credentials live in their respective thirdparty properties files. When several SPI implementations coexist, UploadRestService picks the first one whose `isEnabled()` is true, so `provider` selects exactly one backend.
