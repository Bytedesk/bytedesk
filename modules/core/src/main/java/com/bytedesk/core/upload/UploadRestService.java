/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-03-15 11:35:53
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-05 10:48:03
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.upload;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.stream.Stream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import jakarta.servlet.http.HttpServletRequest;

import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import com.bytedesk.core.constant.I18Consts;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.base.BaseRestService;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserConvertUtils;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.core.upload.storage.UploadObjectStorage;
import com.bytedesk.core.upload.storage.UploadStorageException;
import com.bytedesk.core.upload.storage.UploadStorageFileNotFoundException;
import com.bytedesk.core.utils.BdUploadUtils;
import com.bytedesk.core.utils.ConvertUtils;
import com.bytedesk.core.utils.OutboundUrlPolicy;

import lombok.extern.slf4j.Slf4j;

// https://spring.io/guides/gs/uploading-files
@Slf4j
@Service
public class UploadRestService extends BaseRestService<UploadEntity, UploadRequest, UploadResponse> {

	private final Path uploadDir;

	private final UidUtils uidUtils;

	private final ModelMapper modelMapper;

	private final UploadRepository uploadRepository;

	private final BytedeskProperties bytedeskProperties;

	private final AuthService authService;

	private final UploadSecurityConfig uploadSecurityConfig;

	private final UploadSecurityLogger uploadSecurityLogger;

	private final UploadValidationService uploadValidationService;

	/** 远程拉取连接/读取超时（毫秒） */
	private static final int REMOTE_FETCH_CONNECT_TIMEOUT_MS = 10_000;
	private static final int REMOTE_FETCH_READ_TIMEOUT_MS = 30_000;
	/** 远程拉取最大重定向跳数，每一跳都重新做 SSRF 校验 */
	private static final int REMOTE_FETCH_MAX_REDIRECTS = 3;

	// 可选依赖：水印服务（当 bytedesk.watermark.enabled=false 时不加载）
	private final ObjectProvider<UploadWatermarkService> uploadWatermarkServiceProvider;

	// 可选依赖：对象存储（企业版实现，社区版无实现时仅本地磁盘存储）。
	// 持有 ObjectProvider 而非构造期解析实例，避免与 UploadObjectStorageService
	// （其注入 UploadRestService）形成构造期循环依赖
	private final ObjectProvider<UploadObjectStorage> uploadObjectStorageProvider;

	public UploadRestService(Path uploadDir,
			UidUtils uidUtils,
			ModelMapper modelMapper,
			UploadRepository uploadRepository,
			BytedeskProperties bytedeskProperties,
			AuthService authService,
			UploadSecurityConfig uploadSecurityConfig,
			UploadSecurityLogger uploadSecurityLogger,
			UploadValidationService uploadValidationService,
			ObjectProvider<UploadWatermarkService> uploadWatermarkServiceProvider,
			ObjectProvider<UploadObjectStorage> uploadObjectStorageProvider) {
		this.uploadDir = uploadDir;
		this.uidUtils = uidUtils;
		this.modelMapper = modelMapper;
		this.uploadRepository = uploadRepository;
		this.bytedeskProperties = bytedeskProperties;
		this.authService = authService;
		this.uploadSecurityConfig = uploadSecurityConfig;
		this.uploadSecurityLogger = uploadSecurityLogger;
		this.uploadValidationService = uploadValidationService;
		this.uploadWatermarkServiceProvider = uploadWatermarkServiceProvider;
		this.uploadObjectStorageProvider = uploadObjectStorageProvider;
	}

	/**
	 * 懒解析对象存储实现：企业版上下文中可能同时存在多个实现（core 的 S3 + enterprise 的腾讯云 COS 等），
	 * 取第一个 isEnabled() 的实现；均未启用时返回 null 回落本地磁盘存储，且不会访问任何未启用的实现。
	 * 出现循环依赖异常时同样按无实现处理。
	 */
	private UploadObjectStorage resolveObjectStorage() {
		try {
			// ObjectProvider.stream() 按 bean 名逐个解析，多个实现共存时不会触发 NoUniqueBeanDefinitionException
			for (UploadObjectStorage candidate : uploadObjectStorageProvider.stream().toList()) {
				if (candidate.isEnabled()) {
					return candidate;
				}
			}
			return null;
		} catch (BeanCreationException e) {
			log.warn("对象存储实现加载失败，回落本地磁盘存储: {}", e.getMessage());
			return null;
		} catch (org.springframework.beans.factory.NoUniqueBeanDefinitionException e) {
			log.warn("对象存储实现不唯一且无法判定启用状态，回落本地磁盘存储: {}", e.getMessage());
			return null;
		}
	}

	/**
	 * Uploads an internally prepared file using the currently selected object-storage provider.
	 * Unlike {@link #handleFileUpload(MultipartFile, UploadRequest)}, this does not create an
	 * upload record or fall back to local disk when no object-storage provider is enabled.
	 */
	public String uploadToSelectedObjectStorage(MultipartFile file, String fileName) {
		UploadObjectStorage objectStorage = resolveObjectStorage();
		return objectStorage == null ? null : objectStorage.upload(file, fileName, null);
	}

	@Override
	protected Specification<UploadEntity> createSpecification(UploadRequest request) {
		return UploadSpecification.search(request, authService);
	}

	@Override
	protected Page<UploadEntity> executePageQuery(Specification<UploadEntity> spec, Pageable pageable) {
		return uploadRepository.findAll(spec, pageable);
	}

	@Override
	public Optional<UploadEntity> findByUid(String uid) {
		return uploadRepository.findByUid(uid);
	}

	@Override
	public UploadResponse create(UploadRequest request) {
		UploadEntity upload = modelMapper.map(request, UploadEntity.class);
		upload.setUid(uidUtils.getUid());
		//
		UploadEntity savedUpload = save(upload);
		if (savedUpload == null) {
			throw new UploadStorageException("保存上传记录失败: " + upload.getFileName(), 500);
		}

		return convertToResponse(savedUpload);
	}

	@Override
	public UploadResponse update(UploadRequest request) {
		Optional<UploadEntity> uploadOptional = findByUid(request.getUid());
		if (uploadOptional.isPresent()) {
			UploadEntity upload = uploadOptional.get();
			modelMapper.map(request, upload);
			// 保存
			UploadEntity updatedUpload = save(upload);
			return convertToResponse(updatedUpload);
		} else {
			throw new RuntimeException("Upload with uid '" + request.getUid() + "' not found");
		}
	}

	@Override
	protected UploadEntity doSave(UploadEntity entity) {
		return uploadRepository.save(entity);
	}

	@Override
	public UploadEntity handleOptimisticLockingFailureException(ObjectOptimisticLockingFailureException e, UploadEntity entity) {
		try {
			Optional<UploadEntity> latest = uploadRepository.findByUid(entity.getUid());
			if (latest.isPresent()) {
				UploadEntity latestEntity = latest.get();
				// 合并需要保留的数据
				latestEntity.setStatus(entity.getStatus());
				latestEntity.setFileName(entity.getFileName());
				latestEntity.setFileUrl(entity.getFileUrl());
				// 
				return uploadRepository.save(latestEntity);
			}
		} catch (Exception ex) {
			log.error("无法处理乐观锁冲突: {}", ex.getMessage(), ex);
			throw new RuntimeException("无法处理乐观锁冲突: " + ex.getMessage(), ex);
		}
		return null;
	}

    // ========== 写入路径：均先经 UploadValidationService 校验 ==========

	/**
	 * 远程抓取：仅允许 http/https 且解析到公网地址的 URL，带超时、大小上限、逐跳重定向 SSRF 校验。
	 */
	public String storeFromRemoteUrl(String url, String fileName, UploadRequest request, HttpServletRequest httpRequest) {
		URI uri;
		try {
			uri = OutboundUrlPolicy.validatePublicUrl(url);
		} catch (IllegalArgumentException | java.net.UnknownHostException e) {
			uploadSecurityLogger.logSecurityThreat(null, request, "SSRF_BLOCKED",
				"远程拉取地址不允许: " + (url == null ? "null" : url), httpRequest);
			throw new UploadStorageException("远程地址不允许访问", 400, e);
		}
		log.info("storeFromRemoteUrl url: {}, fileName: {}", url, fileName);
		try {
			HttpURLConnection conn = openValidatedConnection(uri, httpRequest, request);
			long declaredSize = conn.getContentLengthLong();
			long maxBytes = uploadSecurityConfig.getMaxFileSize();
			if (declaredSize > maxBytes) {
				conn.disconnect();
				throw new UploadStorageException("远程文件过大，最大支持" + getFileSizeDescription(), 413);
			}
			try (InputStream remote = conn.getInputStream()) {
				Path tempFile = Files.createTempFile("bytedesk-remote-", ".tmp");
				try {
					long actual = copyWithLimit(remote, tempFile, maxBytes);
					if (actual == 0) {
						throw new UploadStorageException("空文件，无法上传", 400);
					}
					try (InputStream in = Files.newInputStream(tempFile)) {
						uploadValidationService.validateStream(in, actual, fileName, request, httpRequest);
					}
					return publishLocal(tempFile, fileName);
				} finally {
					Files.deleteIfExists(tempFile);
				}
			} finally {
				conn.disconnect();
			}
		} catch (UploadStorageException e) {
			throw e;
		} catch (IOException e) {
			uploadSecurityLogger.logUploadFailure(null, request,
				"从URL下载并保存文件失败: " + (e.getMessage() == null ? "未知错误" : e.getMessage()), httpRequest);
			throw new UploadStorageException(
				"从URL下载并保存文件失败: " + (e.getMessage() == null ? "未知错误" : e.getMessage()), 400, e);
		}
	}

	/**
	 * 打开连接并手动跟随有限次重定向，每一跳都重新做 SSRF 校验（防止 30x 到内网地址）。
	 */
	private HttpURLConnection openValidatedConnection(URI uri, HttpServletRequest httpRequest, UploadRequest request)
			throws IOException {
		URI current = uri;
		for (int hop = 0; hop <= REMOTE_FETCH_MAX_REDIRECTS; hop++) {
			HttpURLConnection conn = (HttpURLConnection) current.toURL().openConnection();
			conn.setInstanceFollowRedirects(false);
			conn.setConnectTimeout(REMOTE_FETCH_CONNECT_TIMEOUT_MS);
			conn.setReadTimeout(REMOTE_FETCH_READ_TIMEOUT_MS);
			conn.setRequestMethod("GET");
			int status = conn.getResponseCode();
			if (status >= 300 && status < 400) {
				String location = conn.getHeaderField("Location");
				conn.disconnect();
				if (location == null || hop == REMOTE_FETCH_MAX_REDIRECTS) {
					throw new UploadStorageException("远程重定向次数过多或缺少目标", 502);
				}
				URI next = current.resolve(location);
				try {
					next = OutboundUrlPolicy.validatePublicUrl(next.toString());
				} catch (IllegalArgumentException | java.net.UnknownHostException e) {
					uploadSecurityLogger.logSecurityThreat(null, request, "SSRF_REDIRECT_BLOCKED",
						"重定向目标不允许: " + location, httpRequest);
					throw new UploadStorageException("重定向目标不允许访问", 400, e);
				}
				current = next;
				continue;
			}
			if (status != HttpURLConnection.HTTP_OK) {
				conn.disconnect();
				throw new UploadStorageException("远程文件不可用: HTTP " + status, 502);
			}
			return conn;
		}
		throw new UploadStorageException("远程重定向次数过多", 502);
	}

	/** 按字节上限复制，超出即中止 */
	private long copyWithLimit(InputStream in, Path target, long maxBytes) throws IOException {
		long total = 0;
		byte[] buffer = new byte[64 * 1024];
		try (OutputStream out = Files.newOutputStream(target)) {
			int n;
			while ((n = in.read(buffer)) != -1) {
				total += n;
				if (total > maxBytes) {
					throw new UploadStorageException("远程文件过大，最大支持" + getFileSizeDescription(), 413);
				}
				out.write(buffer, 0, n);
			}
		}
		return total;
	}

	/**
	 * 本地临时文件导入：仅接受 JVM 临时目录内的文件（渠道先下载到临时文件后调用），不接受任意路径。
	 */
	public String storeLocalFile(java.io.File localFile, String fileName, UploadRequest request,
			HttpServletRequest httpRequest) {
		if (localFile == null || !localFile.isFile()) {
			throw new UploadStorageException("本地文件不存在", 400);
		}
		Path source = localFile.toPath().toAbsolutePath().normalize();
		Path tempRoot = Paths.get(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
		if (!source.startsWith(tempRoot)) {
			uploadSecurityLogger.logSecurityThreat(null, request, "LOCAL_PATH_BLOCKED",
				"本地导入路径不在临时目录内: " + source, httpRequest);
			throw new UploadStorageException("本地文件路径不允许", 400);
		}
		try (InputStream in = Files.newInputStream(source)) {
			long size = Files.size(source);
			uploadValidationService.validateStream(in, size, fileName, request, httpRequest);
			Path tempCopy = Files.createTempFile("bytedesk-local-", ".tmp");
			try {
				Files.copy(source, tempCopy, StandardCopyOption.REPLACE_EXISTING);
				return publishLocal(tempCopy, fileName);
			} finally {
				Files.deleteIfExists(tempCopy);
			}
		} catch (UploadStorageException e) {
			throw e;
		} catch (IOException e) {
			throw new UploadStorageException("读取本地文件失败", 503, e);
		}
	}

	public String storeFromUrl(String url, String fileName) {
		return storeFromUrl(url, fileName, null, null);
	}

	/**
	 * 兼容入口：按 URL 协议分流。http/https 走远程抓取；file: 仅允许临时目录内文件。
	 */
	public String storeFromUrl(String url, String fileName, UploadRequest request, HttpServletRequest httpRequest) {
		if (url == null) {
			throw new UploadStorageException("URL 为空", 400);
		}
		String trimmed = url.trim();
		String schemeLower = trimmed.toLowerCase();
		if (schemeLower.startsWith("http://") || schemeLower.startsWith("https://")) {
			return storeFromRemoteUrl(trimmed, fileName, request, httpRequest);
		}
		if (schemeLower.startsWith("file:")) {
			try {
				return storeLocalFile(Paths.get(URI.create(trimmed)).toFile(), fileName, request, httpRequest);
			} catch (IllegalArgumentException e) {
				throw new UploadStorageException("本地文件路径不允许", 400, e);
			}
		}
		uploadSecurityLogger.logSecurityThreat(null, request, "SSRF_BLOCKED", "不支持的 URL 协议: " + url, httpRequest);
		throw new UploadStorageException("不支持的 URL 协议", 400);
	}

	/** 将已校验的临时文件复制到日期目录（本地存储） */
	private String publishLocal(Path validatedTemp, String fileName) throws IOException {
		String currentDateFolder = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
		Path dateFolderPath = uploadDir.resolve(currentDateFolder);
		Files.createDirectories(dateFolderPath);
		Path destinationFile = resolveInsideUploadDir(dateFolderPath, fileName);
		Files.copy(validatedTemp, destinationFile, StandardCopyOption.REPLACE_EXISTING);
		String uploadPath = currentDateFolder + "/" + destinationFile.getFileName();
		return String.format("%s/file/%s", bytedeskProperties.getUploadUrl(), uploadPath);
	}

	public String store(MultipartFile file, String fileName) {
		return store(file, fileName, null);
	}

	public String store(MultipartFile file, String fileName, UploadRequest request) {
		return store(file, fileName, request, null);
	}

	public String store(MultipartFile file, String fileName, UploadRequest request, HttpServletRequest httpRequest) {
		try {
			if (file == null || file.isEmpty()) {
				throw new UploadStorageException("空文件，无法上传", 400);
			}
			String original = (fileName != null && !fileName.isBlank()) ? fileName : file.getOriginalFilename();
			UploadValidationService.ValidatedUpload validated =
				uploadValidationService.validate(file, original, request, httpRequest);
			String safeFileName = validated.safeFileName();

			String currentDateFolder = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
			Path dateFolderPath = uploadDir.resolve(currentDateFolder);
			Files.createDirectories(dateFolderPath);
			Path destinationFile = resolveInsideUploadDir(dateFolderPath, safeFileName);

			UploadWatermarkService uploadWatermarkService = uploadWatermarkServiceProvider.getIfAvailable();
			if (uploadWatermarkService != null && uploadWatermarkService.shouldAddWatermark(file, request)) {
				log.info("为图片添加水印: {}", safeFileName);
				uploadWatermarkService.addWatermarkToFile(file, destinationFile, request);
			} else {
				try (InputStream inputStream = file.getInputStream()) {
					Files.copy(inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING);
				}
			}
			String uploadPath = currentDateFolder + "/" + safeFileName;
			return String.format("%s/file/%s", bytedeskProperties.getUploadUrl(), uploadPath);
		} catch (IOException e) {
			throw new UploadStorageException(
				"保存文件失败: " + (e.getMessage() == null ? "未知错误" : e.getMessage()), 503, e);
		}
	}

	/** 已由 handleFileUpload 校验过的文件直接落盘，避免重复读取 Multipart 流做二次校验 */
	private String storeValidated(MultipartFile file, UploadValidationService.ValidatedUpload validated, UploadRequest request) {
		try {
			String safeFileName = validated.safeFileName();
			String currentDateFolder = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
			Path dateFolderPath = uploadDir.resolve(currentDateFolder);
			Files.createDirectories(dateFolderPath);
			Path destinationFile = resolveInsideUploadDir(dateFolderPath, safeFileName);
			UploadWatermarkService uploadWatermarkService = uploadWatermarkServiceProvider.getIfAvailable();
			if (uploadWatermarkService != null && uploadWatermarkService.shouldAddWatermark(file, request)) {
				log.info("为图片添加水印: {}", safeFileName);
				uploadWatermarkService.addWatermarkToFile(file, destinationFile, request);
			} else {
				try (InputStream inputStream = file.getInputStream()) {
					Files.copy(inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING);
				}
			}
			String uploadPath = currentDateFolder + "/" + safeFileName;
			return String.format("%s/file/%s", bytedeskProperties.getUploadUrl(), uploadPath);
		} catch (IOException e) {
			throw new UploadStorageException(
				"保存文件失败: " + (e.getMessage() == null ? "未知错误" : e.getMessage()), 503, e);
		}
	}

	/** 规范化并校验目标路径必须位于 baseDir 内（防路径穿越） */
	private Path resolveInsideUploadDir(Path baseDir, String fileName) {
		Path base = baseDir.toAbsolutePath().normalize();
		Path target = base.resolve(fileName).normalize().toAbsolutePath();
		if (!target.startsWith(base) || target.getParent() == null || !target.getParent().equals(base)) {
			throw new UploadStorageException("非法文件路径（疑似路径穿越攻击）", 400);
		}
		return target;
	}

    // ========== 安全辅助方法 ========== 
    // 文件类型白名单校验 - 使用配置化的安全策略（public 供企业版对象存储实现复用同一套校验规则）
    public boolean isAllowedFileType(String fileName, String contentType) {
        String ext = UploadSecurityConfig.normalizeExtension(getFileExt(fileName));
        // 主动内容（含 svg/svgz）与不在白名单的扩展名一律拒绝；audit 模式下仅放行并记录
        return uploadSecurityConfig.isExtensionAllowed(ext, new boolean[1]);
    }

    /**
     * 扩展名策略校验，并在 audit 模式放行时记录审计；返回是否允许
     */
    public boolean isAllowedFileType(String fileName, String contentType, boolean[] auditRejected) {
        return uploadSecurityConfig.isExtensionAllowed(UploadSecurityConfig.normalizeExtension(getFileExt(fileName)), auditRejected);
    }

    public boolean isImageFile(String fileName, String contentType) {
        return BdUploadUtils.isImageFile(fileName, contentType);
    }

    public String getFileExt(String fileName) {
        return BdUploadUtils.getFileExtension(fileName);
    }

    // 文件名过滤与重命名 - 使用配置化的安全策略
    public String filterAndRenameFileName(String fileName) {
        return uploadValidationService.filterAndRenameFileName(fileName);
    }

    // 文件大小校验
    public boolean isFileSizeValid(long fileSize) {
        return uploadSecurityConfig.isFileSizeValid(fileSize);
    }

    // 获取文件大小限制描述
    public String getFileSizeDescription() {
        return uploadSecurityConfig.getMaxFileSizeDescription();
    }

	public Stream<Path> loadAll() {
		try {
			return Files.walk(this.uploadDir, 1)
					.filter(path -> !path.equals(this.uploadDir))
					.map(this.uploadDir::relativize);
		} catch (IOException e) {
			throw new UploadStorageException("Failed to read stored files", e);
		}
	}

	/**
	 * 从 UploadEntity 加载文件资源
	 * 优先使用 fileUrl，如果 fileUrl 为空则使用 fileName
	 * 
	 * @param upload UploadEntity 对象
	 * @return Resource
	 */
	public Resource loadAsResource(UploadEntity upload) {
		if (upload.getFileUrl() != null && !upload.getFileUrl().isEmpty()) {
			// 对象存储直链（{endpoint}/{bucket}/{objectPath}）：经对象存储客户端下载到临时文件后返回资源，
			// 否则本地存储逻辑无法识别该 URL，会回落到原始文件名导致 Invalid filename format
			UploadObjectStorage objectStorage = resolveObjectStorage();
			if (objectStorage != null) {
				Resource objectResource = objectStorage.tryLoad(upload.getFileUrl());
				if (objectResource != null) {
					return objectResource;
				}
			}
			// 从 fileUrl 中提取相对路径
			String relativePath = extractRelativePathFromUrl(upload.getFileUrl());
			if (relativePath != null) {
				return loadAsResource(relativePath);
			}
		}
		// 如果 fileUrl 为空或提取失败，则使用 fileName
		return loadAsResource(upload.getFileName());
	}

	/**
	 * 从文件URL中提取相对路径
	 * 例如：http://127.0.0.1:9003/file/2025/09/05/1757039824330_8577.pdf 
	 * 提取为：2025/09/05/1757039824330_8577.pdf
	 * 
	 * @param fileUrl 完整的文件URL
	 * @return 相对路径，如果提取失败返回null
	 */
	private String extractRelativePathFromUrl(String fileUrl) {
		return BdUploadUtils.extractRelativePathFromUrl(fileUrl);
	}

	/**
	 * 加载文件资源
	 * Resource resource2 = uploadRestService.loadAsResource("2025/09/05/1757039824330_8577.pdf");
	 * 
	 * @param filenameOrPath 文件名（如：20240916144702_身份证-背面.jpg）或完整路径（如：2025/09/05/1757039824330_8577.pdf）
	 * @return Resource
	 */
	public Resource loadAsResource(String filenameOrPath) {
		if (filenameOrPath == null || filenameOrPath.trim().isEmpty()) {
			throw new UploadStorageFileNotFoundException("File path is empty");
		}

		String normalizedInput = filenameOrPath.trim();
		// Accept full upload URL input and normalize it to relative storage path.
		if (normalizedInput.startsWith("http://") || normalizedInput.startsWith("https://")) {
			String relativePath = extractRelativePathFromUrl(normalizedInput);
			if (relativePath != null && !relativePath.isEmpty()) {
				normalizedInput = relativePath;
				log.info("Normalized file URL to relative path: {} -> {}", filenameOrPath, normalizedInput);
			}
		}

		String datePath;
		String filename;
		
		// 判断是否包含路径分隔符
		if (normalizedInput.contains("/")) {
			// 包含路径分隔符，说明是完整路径格式：2025/09/05/filename.ext
			int lastSlashIndex = normalizedInput.lastIndexOf("/");
			datePath = normalizedInput.substring(0, lastSlashIndex);
			filename = normalizedInput.substring(lastSlashIndex + 1);
			log.info("Loading file from full path: {}, datePath: {}, filename: {}", normalizedInput, datePath, filename);
		} else {
			// 不包含路径分隔符，说明是文件名格式：20240916144702_身份证-背面.jpg
			// 使用工具类提取日期路径
			datePath = BdUploadUtils.extractDatePathFromTimestampFileName(normalizedInput);
			if (datePath == null) {
				throw new UploadStorageFileNotFoundException("Invalid filename format: " + normalizedInput);
			}
			filename = normalizedInput;
			log.info("Loading file from filename: {}, extracted datePath: {}", normalizedInput, datePath);
		}
		
		// 构建文件夹路径：读取路径不再创建目录，规范化后必须仍在上传根目录内
		Path uploadRoot = this.uploadDir.toAbsolutePath().normalize();
		Path filePath = uploadRoot.resolve(datePath).resolve(filename).normalize().toAbsolutePath();
		if (!filePath.startsWith(uploadRoot)) {
			log.warn("Rejected file path outside upload dir: {}", filenameOrPath);
			throw new UploadStorageFileNotFoundException("File not found: " + filename);
		}
		Path dateFolderPath = filePath.getParent();
		if (dateFolderPath == null || !Files.isDirectory(dateFolderPath)) {
			log.warn("File directory does not exist: {}", dateFolderPath);
			throw new UploadStorageFileNotFoundException("File not found: " + filename);
		}
		log.info("Full file path: {}", filePath);

		try {
			if (Files.exists(filePath)) {
				Resource resource = new UrlResource(filePath.toUri());
				if (resource.exists() || resource.isReadable()) {
					log.info("Successfully loaded resource: {}", filePath);
					return resource;
				} else {
					throw new UploadStorageFileNotFoundException(
							"Could not read file: " + filename);
				}
			} else {
				log.error("File does not exist: {}", filePath);
				throw new UploadStorageFileNotFoundException(
						"File not found: " + filename);
			}
		} catch (MalformedURLException e) {
			throw new UploadStorageFileNotFoundException("Could not read file: " + filename, e);
		}
	}

	public void initUploadDir() {
		try {
			Files.createDirectories(uploadDir);
		} catch (IOException e) {
			throw new UploadStorageException(
				"初始化上传目录失败（请检查磁盘权限/路径配置）: " + (e.getMessage() == null ? "未知错误" : e.getMessage()),
				503,
				e
			);
		}
	}

	public void deleteFile(String filename) {
		Path filePath = uploadDir.resolve(filename);
		if (Files.exists(filePath)) {
			try {
				Files.delete(filePath);
			} catch (IOException e) {
				throw new RuntimeException("Failed to delete file: " + filename, e);
			}
		} else {
			throw new RuntimeException(I18Consts.withArgs(I18Consts.I18N_FILE_NOT_FOUND, filename));
		}
	}

	// 删除整个上传文件夹，危险操作，暂时注释掉
	public void deleteAll() {
		FileSystemUtils.deleteRecursively(uploadDir.toFile());
	}

	@Override
	public void deleteByUid(String uid) {
		Optional<UploadEntity> uploadOptional = findByUid(uid);
		if (uploadOptional.isPresent()) {
			uploadOptional.get().setDeleted(true);
			save(uploadOptional.get());
		} else {
			throw new RuntimeException("Upload with uid '" + uid + "' not found");
		}
	}

	@Override
	public void delete(UploadRequest entity) {
		deleteByUid(entity.getUid());
	}

	@Override
	public UploadResponse convertToResponse(UploadEntity entity) {
		return ConvertUtils.convertToUploadResponse(entity);
	}

	public UploadResponse handleFileUpload(MultipartFile file, UploadRequest request) {
		return handleFileUpload(file, request, null);
	}

	public UploadResponse handleFileUpload(MultipartFile file, UploadRequest request, HttpServletRequest httpRequest) {
		log.info("handleFileUpload fileName: {}, fileType: {}, kbType {}, extra {}", 
			request.getFileName(), request.getFileType(), request.getKbType(), request.getExtra());

		try {
			// 1-3. 统一校验：空检查/文件名过滤重命名/扩展名策略（默认拒绝）/大小/签名/图片解码/病毒扫描
			UploadValidationService.ValidatedUpload validated =
				uploadValidationService.validate(file, request, httpRequest);
			String originalFileName = file.getOriginalFilename();
			String safeFileName = validated.safeFileName();

			UserEntity user = authService.getUser();
			UserProtobuf userProtobuf = null;
			if (user == null) {
				userProtobuf = UserProtobuf.builder()
					.uid(request.getVisitorUid())
					.nickname(request.getVisitorNickname())
					.avatar(request.getVisitorAvatar())
					.build();
			} else {
				userProtobuf = UserConvertUtils.convertToUserProtobuf(user);
				request.setUserUid(user.getUid());
				request.setOrgUid(user.getOrgUid());
			}

			// 4. 存储文件并获取实际的文件URL（对象存储为可选依赖：社区版无实现或 provider=local 时回落本地磁盘）
			UploadObjectStorage uploadObjectStorage = resolveObjectStorage();
			String fileUrl;
			if (uploadObjectStorage != null) {
				log.info("对象存储已启用，使用对象存储保存文件: provider={}", bytedeskProperties.getStorageProviderName());
				fileUrl = uploadObjectStorage.upload(file, safeFileName, request);
			} else {
				log.info("对象存储未启用（provider={}），使用本地文件系统存储文件", bytedeskProperties.getStorageProviderName());
				fileUrl = storeValidated(file, validated, request);
			}
			if (fileUrl == null || fileUrl.trim().isEmpty()) {
				throw new UploadStorageException("文件上传失败：未获取到文件地址", 503);
			}

			// 5. 从fileUrl中提取实际存储的文件名（用于日志记录）
			String actualStoredFileName = fileUrl.substring(fileUrl.lastIndexOf("/") + 1);
			log.info("实际存储的文件名: {}, 原始文件名: {}", actualStoredFileName, originalFileName);
			
			// 6. 设置到request中：fileName保留原始文件名，fileUrl包含安全处理后的路径
			request.setFileName(originalFileName);  // 保留原始文件名供前端显示
			request.setFileUrl(fileUrl);            // 实际存储路径（可能包含安全重命名）
			request.setType(request.getKbType());
			request.setUser(userProtobuf.toJson());
			
			UploadResponse response = create(request);
			
			// 记录成功日志
			uploadSecurityLogger.logUploadSuccess(file, request, fileUrl, httpRequest);
			
			return response;
			
		} catch (UploadStorageException e) {
			// 记录失败日志
			uploadSecurityLogger.logUploadFailure(file, request, e.getMessage(), httpRequest);
			throw e;
		} catch (Exception e) {
			// 记录失败日志
			uploadSecurityLogger.logUploadFailure(file, request, "系统内部错误: " + e.getMessage(), httpRequest);
			throw new UploadStorageException("文件上传失败: " + (e.getMessage() == null ? "系统内部错误" : e.getMessage()), 500, e);
		}
	}

}
