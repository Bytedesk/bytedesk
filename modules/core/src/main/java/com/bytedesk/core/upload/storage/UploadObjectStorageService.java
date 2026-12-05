/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-11-19
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *   selling, reselling, or hosting Bytedesk IM as a service is breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *   contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.upload.storage;

import java.nio.file.Files;
import java.nio.file.Path;


import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.upload.UploadRequest;
import com.bytedesk.core.upload.UploadRestService;
import com.bytedesk.core.utils.BdUploadUtils;
import com.bytedesk.core.upload.minio.UploadMinioService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * S3 兼容对象存储实现：bytedesk.storage.provider=s3 时接管上传/读取路由。
 * 云厂商原生 SDK 路由（tencent / aliyun）由 enterprise/core 提供独立 SPI 实现。
 *
 * 不再使用启动期 @Conditional（SuperDisk 后台可运行时热切换 provider），
 * 是否启用由 isEnabled() 读取 BytedeskProperties 实时判定；
 * 社区版无此实现，上传回落本地磁盘存储。provider=tencent（腾讯云 COS）由
 * enterprise/core 的独立实现接管，本实现仅在 provider=s3 时生效。
 *
 * 校验规则（文件名过滤、类型白名单、大小限制、图片内容校验）复用 core
 * UploadRestService 同一套配置化安全策略，保证本地存储与对象存储行为一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadObjectStorageService implements UploadObjectStorage {

	private final BytedeskProperties bytedeskProperties;

	private final UploadRestService uploadRestService;

	private final UploadMinioService uploadMinioService;

	@Override
	public boolean isEnabled() {
		return bytedeskProperties != null && bytedeskProperties.isS3StorageEnabled();
	}

	@Override
	public String upload(MultipartFile file, String fileName, UploadRequest request) {
		if (!isEnabled()) {
			throw new UploadStorageException("存储服务未启用（S3 对象存储）", 503);
		}

		try {
			if (file == null || file.isEmpty()) {
				throw new UploadStorageException("空文件，无法上传", 400);
			}

			// 校验由 core UploadRestService.handleFileUpload 统一完成（handleFileUpload → 此处），
			// 本方法只做防御性兜底：文件名过滤/重命名 + 扩展名策略（避免被其他调用方直接调用时绕过）
			fileName = uploadRestService.filterAndRenameFileName(fileName);
			if (!uploadRestService.isAllowedFileType(fileName, file.getContentType())) {
				String ext = uploadRestService.getFileExt(fileName);
				throw new UploadStorageException((ext == null || ext.isEmpty()) ? "不支持的文件类型" : ("不支持的文件类型: ." + ext), 415);
			}
			if (!uploadRestService.isFileSizeValid(file.getSize())) {
				throw new UploadStorageException("文件过大，最大支持" + uploadRestService.getFileSizeDescription(), 413);
			}

			// 根据文件类型选择存储文件夹
			String folder = getFolderByFileType(file, request);

			// 上传到对象存储
			String fileUrl = uploadMinioService.uploadFile(file, fileName, folder);

			log.info("文件已成功上传到对象存储: {}", fileUrl);
			return fileUrl;

		} catch (UploadStorageException e) {
			log.error("上传文件到对象存储失败: {}", e.getMessage(), e);
			throw e;
		} catch (Exception e) {
			log.error("上传文件到对象存储失败: {}", e.getMessage(), e);
			throw new UploadStorageException(
					"存储服务异常（对象存储）: " + (e.getMessage() == null ? "未知错误" : e.getMessage()), 503, e);
		}
	}

	@Override
	public Resource tryLoad(String fileUrl) {
		if (!isEnabled()) {
			return null;
		}
		String objectPath = extractObjectPath(fileUrl);
		if (!StringUtils.hasText(objectPath)) {
			return null;
		}
		try {
			String extension = BdUploadUtils.getFileExtension(objectPath);
			String suffix = StringUtils.hasText(extension) ? "." + extension : ".tmp";
			Path tempFile = Files.createTempFile("bytedesk-upload-object-", suffix);
			uploadMinioService.downloadObject(objectPath, tempFile);
			tempFile.toFile().deleteOnExit();
			log.info("Loaded object storage resource: fileUrl={}, objectPath={}, tempFile={}",
					fileUrl, objectPath, tempFile);
			return new UrlResource(tempFile.toUri());
		} catch (Exception e) {
			log.warn("Failed to load object, fallback to local storage lookup. fileUrl={}, objectPath={}, reason={}",
					fileUrl, objectPath, e.getMessage());
			return null;
		}
	}

	@Override
	public void download(String objectPath, Path targetFile) {
		if (!isEnabled()) {
			throw new UploadStorageException("存储服务未启用（S3 对象存储）", 503);
		}
		uploadMinioService.downloadObject(objectPath, targetFile);
	}

	/**
	 * 从对象存储直链 URL 提取对象路径：
	 * http://127.0.0.1:19000/bytedesk/documents/xxx.xlsx → documents/xxx.xlsx
	 */
	private String extractObjectPath(String fileUrl) {
		String normalized = fileUrl == null ? null : fileUrl.trim();
		String endpoint = trimTrailingSlash(bytedeskProperties.resolveStorageEndpoint());
		String bucket = bytedeskProperties.resolveStorageBucketName() == null ? null
				: bytedeskProperties.resolveStorageBucketName().trim();
		if (normalized == null || normalized.isEmpty() || !StringUtils.hasText(endpoint) || !StringUtils.hasText(bucket)) {
			return null;
		}
		String prefix = endpoint + "/" + bucket + "/";
		if (!normalized.startsWith(prefix)) {
			return null;
		}
		String objectPath = normalized.substring(prefix.length());
		int queryIndex = objectPath.indexOf('?');
		if (queryIndex >= 0) {
			objectPath = objectPath.substring(0, queryIndex);
		}
		int fragmentIndex = objectPath.indexOf('#');
		if (fragmentIndex >= 0) {
			objectPath = objectPath.substring(0, fragmentIndex);
		}
		return StringUtils.hasText(objectPath) ? objectPath : null;
	}

	private String trimTrailingSlash(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		while (trimmed.endsWith("/")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed;
	}

	/**
	 * 根据文件类型和请求信息确定对象存储文件夹
	 */
	private String getFolderByFileType(MultipartFile file, UploadRequest request) {
		String contentType = file.getContentType();
		String fileName = file.getOriginalFilename();

		String folder = BdUploadUtils.getFileFolderByType(fileName, contentType);

		if (request != null && request.getKbType() != null) {
			switch (request.getKbType().toLowerCase()) {
				case "avatar":
					return "avatars";
				case "attachment":
					return "attachments";
				default:
					break;
			}
		}

		return folder;
	}
}
