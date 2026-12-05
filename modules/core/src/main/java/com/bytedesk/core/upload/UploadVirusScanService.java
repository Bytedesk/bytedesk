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

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.upload.storage.UploadStorageException;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * 病毒扫描门面：enable-virus-scan=false 时不扫描；启用但无实现/扫描异常时拒绝上传（fail-closed）。
 */
@Slf4j
@Service
public class UploadVirusScanService {

    private final UploadSecurityConfig uploadSecurityConfig;

    private final org.springframework.beans.factory.ObjectProvider<UploadVirusScanner> scannerProvider;

    private volatile boolean warnedMissingScanner;

    public UploadVirusScanService(UploadSecurityConfig uploadSecurityConfig,
            org.springframework.beans.factory.ObjectProvider<UploadVirusScanner> scannerProvider) {
        this.uploadSecurityConfig = uploadSecurityConfig;
        this.scannerProvider = scannerProvider;
    }

    @PostConstruct
    public void logStartupState() {
        if (uploadSecurityConfig.isEnableVirusScan() && scannerProvider.getIfAvailable() == null) {
            log.warn("bytedesk.upload.security.enable-virus-scan=true 但未配置 UploadVirusScanner 实现，"
                + "启用扫描的所有上传将被拒绝（fail-closed）。请接入扫描器或关闭该配置。");
        }
    }

    /**
     * 扫描 Multipart 文件。未启用扫描时直接返回；启用时任何异常均抛 UploadStorageException。
     */
    public void scan(MultipartFile file, String safeFileName) {
        if (!uploadSecurityConfig.isEnableVirusScan()) {
            return;
        }
        UploadVirusScanner scanner = scannerProvider.getIfAvailable();
        if (scanner == null) {
            if (!warnedMissingScanner) {
                warnedMissingScanner = true;
                log.error("病毒扫描已启用但缺少实现，拒绝上传: {}", safeFileName);
            }
            throw new UploadStorageException("病毒扫描不可用，上传被拒绝", 503);
        }
        try (InputStream in = file.getInputStream()) {
            String threat = scanner.scan(in, safeFileName);
            if (threat != null && !threat.isBlank()) {
                throw new UploadStorageException("病毒扫描未通过: " + threat, 422);
            }
        } catch (IOException e) {
            throw new UploadStorageException("病毒扫描失败（读取文件异常）", 503, e);
        } catch (UploadStorageException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("病毒扫描器异常，拒绝上传: {}", e.getMessage());
            throw new UploadStorageException("病毒扫描器异常，上传被拒绝", 503, e);
        }
    }

    /**
     * 扫描输入流（供 storeFromUrl 等非 Multipart 路径使用，调用方负责流的生命周期）。
     */
    public void scan(InputStream in, String safeFileName) {
        if (!uploadSecurityConfig.isEnableVirusScan()) {
            return;
        }
        UploadVirusScanner scanner = scannerProvider.getIfAvailable();
        if (scanner == null) {
            throw new UploadStorageException("病毒扫描不可用，上传被拒绝", 503);
        }
        try {
            String threat = scanner.scan(in, safeFileName);
            if (threat != null && !threat.isBlank()) {
                throw new UploadStorageException("病毒扫描未通过: " + threat, 422);
            }
        } catch (UploadStorageException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new UploadStorageException("病毒扫描器异常，上传被拒绝", 503, e);
        }
    }

    /**
     * 扫描是否已启用（调用方据此决定是否需要可重复读的流）
     */
    public boolean isEnabled() {
        return uploadSecurityConfig.isEnableVirusScan();
    }
}
