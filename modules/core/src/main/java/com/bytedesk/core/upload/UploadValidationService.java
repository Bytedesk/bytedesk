/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-04
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.upload;

import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.upload.storage.UploadStorageException;
import com.bytedesk.core.utils.BdUploadUtils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 统一上传校验入口：所有写入路径（handleFileUpload / store / storeFromUrl / 对象存储 / MinIO 端点）
 * 必须在文件写入任何可访问位置之前经过此处，避免校验副本散落与旁路。
 *
 * 校验顺序：空检查 → 文件名过滤/重命名 → 扩展名策略（默认拒绝）→ 大小 → 文件签名 → 图片解码 → 病毒扫描。
 * 每一步失败均记录审计日志并抛出 UploadStorageException。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadValidationService {

    /** 图片解码像素上限，防止图片解码炸弹 */
    static final long MAX_IMAGE_PIXELS = 40_000_000L;

    private final UploadSecurityConfig uploadSecurityConfig;

    private final UploadSecurityLogger uploadSecurityLogger;

    private final UploadVirusScanService uploadVirusScanService;

    /**
     * 已通过校验的上传描述。调用方必须使用 safeFileName 与 contentType，不得再自行改写文件名或信任客户端 Content-Type。
     */
    public record ValidatedUpload(String safeFileName, String extension, String contentType, long size) {
    }

    /**
     * 校验 Multipart 文件
     */
    public ValidatedUpload validate(MultipartFile file, UploadRequest request, HttpServletRequest httpRequest) {
        return validate(file, file == null ? null : file.getOriginalFilename(), request, httpRequest);
    }

    /**
     * 校验 Multipart 文件；fileName 为调用方指定的基础文件名（为空时取原始文件名）
     */
    public ValidatedUpload validate(MultipartFile file, String fileName, UploadRequest request,
            HttpServletRequest httpRequest) {
        if (file == null || file.isEmpty()) {
            uploadSecurityLogger.logUploadFailure(file, request, "空文件", httpRequest);
            throw new UploadStorageException("空文件，无法上传", 400);
        }
        String originalFileName = (fileName != null && !fileName.isBlank()) ? fileName : file.getOriginalFilename();
        if (originalFileName == null || originalFileName.trim().isEmpty()) {
            uploadSecurityLogger.logUploadFailure(file, request, "文件名为空", httpRequest);
            throw new UploadStorageException("文件名为空，无法上传", 400);
        }
        String safeFileName = filterAndRenameFileName(originalFileName);
        String extension = BdUploadUtils.getFileExtension(safeFileName);

        // 扩展名策略：主动内容永远拒绝；未在白名单 strict 拒绝 / audit 放行并记录
        if (uploadSecurityConfig.isActiveContentExtension(extension)) {
            uploadSecurityLogger.logSecurityThreat(file, request, "ACTIVE_CONTENT",
                "主动内容/服务端脚本扩展名禁止上传: ." + extension, httpRequest);
            throw new UploadStorageException("不支持的文件类型: ." + extension, 415);
        }
        boolean[] auditRejected = new boolean[1];
        if (!uploadSecurityConfig.isExtensionAllowed(extension, auditRejected)) {
            uploadSecurityLogger.logSecurityThreat(file, request, "ILLEGAL_FILE_TYPE",
                "不支持的文件类型: ." + extension, httpRequest);
            throw new UploadStorageException("不支持的文件类型: ." + extension, 415);
        }
        if (auditRejected[0]) {
            log.warn("[upload-audit] 扩展名 .{} 不在白名单，audit 模式暂放行，strict 模式将拒绝。fileName={}",
                extension, originalFileName);
        }

        if (!isFileSizeValid(file.getSize())) {
            String reason = "文件过大，最大支持" + getFileSizeDescription();
            uploadSecurityLogger.logUploadFailure(file, request, reason, httpRequest);
            throw new UploadStorageException(reason, 413);
        }

        validateSignature(file, extension, request, httpRequest);
        validateImage(file, safeFileName, request, httpRequest);
        uploadVirusScanService.scan(file, safeFileName);

        return new ValidatedUpload(safeFileName, extension,
            BdUploadUtils.resolveContentType(safeFileName), file.getSize());
    }

    /**
     * 校验流式内容（storeFromUrl / uploadFromUrl），调用方保证流可重复读或仅需读一次。
     * 不做图片解码（避免重复读取），仅做文件名/策略/大小/签名/扫描。
     */
    public ValidatedUpload validateStream(InputStream in, long size, String fileName, UploadRequest request,
            HttpServletRequest httpRequest) {
        if (size <= 0) {
            uploadSecurityLogger.logUploadFailure(null, request, "空文件", httpRequest);
            throw new UploadStorageException("空文件，无法上传", 400);
        }
        String safeFileName = filterAndRenameFileName(fileName);
        String extension = BdUploadUtils.getFileExtension(safeFileName);
        if (uploadSecurityConfig.isActiveContentExtension(extension)) {
            uploadSecurityLogger.logSecurityThreat(null, request, "ACTIVE_CONTENT",
                "主动内容/服务端脚本扩展名禁止上传: ." + extension, httpRequest);
            throw new UploadStorageException("不支持的文件类型: ." + extension, 415);
        }
        boolean[] auditRejected = new boolean[1];
        if (!uploadSecurityConfig.isExtensionAllowed(extension, auditRejected)) {
            uploadSecurityLogger.logSecurityThreat(null, request, "ILLEGAL_FILE_TYPE",
                "不支持的文件类型: ." + extension, httpRequest);
            throw new UploadStorageException("不支持的文件类型: ." + extension, 415);
        }
        if (auditRejected[0]) {
            log.warn("[upload-audit] 扩展名 .{} 不在白名单，audit 模式暂放行。fileName={}", extension, fileName);
        }
        if (!isFileSizeValid(size)) {
            uploadSecurityLogger.logUploadFailure(null, request, "文件过大，最大支持" + getFileSizeDescription(), httpRequest);
            throw new UploadStorageException("文件过大，最大支持" + getFileSizeDescription(), 413);
        }
        String detected = BdUploadUtils.detectSignatureMimeType(in);
        if (!BdUploadUtils.isSignatureConsistent(extension, detected)) {
            uploadSecurityLogger.logSecurityThreat(null, request, "SIGNATURE_MISMATCH",
                "文件签名与扩展名不符: ." + extension + " 检测为 " + detected, httpRequest);
            throw new UploadStorageException("文件内容与扩展名不符", 422);
        }
        uploadVirusScanService.scan(in, safeFileName);
        return new ValidatedUpload(safeFileName, extension, BdUploadUtils.resolveContentType(safeFileName), size);
    }

    private void validateSignature(MultipartFile file, String extension, UploadRequest request,
            HttpServletRequest httpRequest) {
        try (InputStream in = file.getInputStream()) {
            String detected = BdUploadUtils.detectSignatureMimeType(in);
            if (!BdUploadUtils.isSignatureConsistent(extension, detected)) {
                uploadSecurityLogger.logSecurityThreat(file, request, "SIGNATURE_MISMATCH",
                    "文件签名与扩展名不符: ." + extension + " 检测为 " + detected, httpRequest);
                throw new UploadStorageException("文件内容与扩展名不符", 422);
            }
        } catch (IOException e) {
            throw new UploadStorageException("读取文件失败", 503, e);
        }
    }

    private void validateImage(MultipartFile file, String safeFileName, UploadRequest request,
            HttpServletRequest httpRequest) {
        if (!uploadSecurityConfig.isEnableImageValidation()) {
            return;
        }
        if (!BdUploadUtils.isImageFile(safeFileName, null)) {
            return;
        }
        try (InputStream in = file.getInputStream(); ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            if (iis == null) {
                throw rejectFakeImage(file, request, httpRequest);
            }
            java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw rejectFakeImage(file, request, httpRequest);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_IMAGE_PIXELS) {
                    uploadSecurityLogger.logSecurityThreat(file, request, "IMAGE_BOMB",
                        "图片像素超过上限: " + width + "x" + height, httpRequest);
                    throw new UploadStorageException("图片尺寸过大", 422);
                }
                // 实际解码首个分块，确认内容可解析（伪造扩展名的非图片在此失败）
                reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof UploadStorageException) {
                throw (UploadStorageException) e;
            }
            throw rejectFakeImage(file, request, httpRequest);
        }
    }

    private UploadStorageException rejectFakeImage(MultipartFile file, UploadRequest request,
            HttpServletRequest httpRequest) {
        uploadSecurityLogger.logSecurityThreat(file, request, "FAKE_IMAGE", "图片内容校验失败", httpRequest);
        return new UploadStorageException("图片内容校验失败（文件可能已损坏或伪造扩展名）", 422);
    }

    /**
     * 文件名过滤与重命名 - 使用配置化的安全策略
     */
    public String filterAndRenameFileName(String fileName) {
        if (fileName == null) {
            fileName = "file";
        }
        if (fileName.length() > uploadSecurityConfig.getMaxFileNameLength()) {
            fileName = BdUploadUtils.truncateFileName(fileName, uploadSecurityConfig.getMaxFileNameLength());
        }
        if (uploadSecurityConfig.isEnableFileNameFilter()) {
            fileName = BdUploadUtils.sanitizeFileName(fileName);
        }
        if (uploadSecurityConfig.isForceRename()) {
            fileName = BdUploadUtils.generateSafeFileName(fileName);
        }
        return fileName;
    }

    public boolean isFileSizeValid(long fileSize) {
        return uploadSecurityConfig.isFileSizeValid(fileSize);
    }

    /**
     * 扩展名策略校验（供 MinIO URL 上传等非 Multipart 入口使用）
     */
    public boolean isExtensionAllowed(String extension) {
        return !uploadSecurityConfig.isActiveContentExtension(extension)
            && uploadSecurityConfig.isExtensionAllowed(extension, new boolean[1]);
    }

    public String getFileSizeDescription() {
        return uploadSecurityConfig.getMaxFileSizeDescription();
    }
}
