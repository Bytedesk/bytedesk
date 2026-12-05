/**
 * S3 兼容对象存储（企业版功能，自 modules/core 迁入）。
 *
 * <p>io.minio 客户端为通用 S3 客户端，支持 MinIO / RustFS / AWS S3 /
 * 阿里云 OSS / 腾讯云 COS 等任意 S3 兼容后端；
 * bytedesk.storage.provider=s3 时启用，经 UploadObjectStorageService
 * 接管 core 上传路由。
 */
@NullMarked
package com.bytedesk.core.upload.minio;

import org.jspecify.annotations.NullMarked;
