/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.kbase.llm_file.image;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.core.utils.BdDateUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 图片向量任务的生命周期（规划 §5.1）。
 *
 * <p>本类只管理任务记录与状态机，<b>不读取媒体、不调用上游、不写向量</b>；实际向量化由 {@code modules/ai}
 * 中的消费者在拿到已验证的向量空间配置后执行。幂等由 {@code (uploadUid, kbUid, spaceTag)} 唯一约束保证：
 * 并发创建时第二个事务会收到约束冲突，此时回读已有记录。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileImageVectorService {

    private static final Set<String> ACTIVE_STATUSES = Set.of(
            ImageVectorStatusEnum.NEW.name(), ImageVectorStatusEnum.PROCESSING.name());

    private final FileImageVectorRepository repository;

    private final UidUtils uidUtils;

    /** 创建任务的入参；{@code contentVersion} / {@code mimeType} 在探测到真实内容后可后补。 */
    public record NewTask(String uploadUid, String kbUid, String fileUid, String spaceTag,
            String orgUid, String userUid) {

        public NewTask {
            if (!StringUtils.hasText(uploadUid) || !StringUtils.hasText(kbUid) || !StringUtils.hasText(spaceTag)) {
                throw new IllegalArgumentException("uploadUid, kbUid and spaceTag are required");
            }
        }
    }

    /** 结果：记录 + 是否由本次调用创建。 */
    public record FindOrCreateResult(FileImageVectorEntity entity, boolean created) {
    }

    /**
     * 按幂等键查找或创建任务。终态（SUCCESS/CANCELLED）记录不重跑；ERROR 记录保留原样，由重试入口显式重置。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FindOrCreateResult findOrCreate(NewTask task) {
        Optional<FileImageVectorEntity> existing = repository
                .findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse(task.uploadUid(), task.kbUid(), task.spaceTag());
        if (existing.isPresent()) {
            return new FindOrCreateResult(existing.get(), false);
        }
        FileImageVectorEntity entity = FileImageVectorEntity.builder()
                .uploadUid(task.uploadUid())
                .kbUid(task.kbUid())
                .fileUid(task.fileUid())
                .spaceTag(task.spaceTag())
                .orgUid(StringUtils.hasText(task.orgUid()) ? task.orgUid() : "")
                .userUid(task.userUid())
                .status(ImageVectorStatusEnum.NEW.name())
                .build();
        entity.setUid(uidUtils.getUid());
        try {
            return new FindOrCreateResult(repository.saveAndFlush(entity), true);
        } catch (DataIntegrityViolationException e) {
            // 另一事务已抢先创建：回读已有记录
            log.info("Image vector task already exists for upload={}, kb={}, space={}",
                    task.uploadUid(), task.kbUid(), task.spaceTag());
            FileImageVectorEntity concurrent = repository
                    .findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse(task.uploadUid(), task.kbUid(), task.spaceTag())
                    .orElseThrow(() -> e);
            return new FindOrCreateResult(concurrent, false);
        }
    }

    @Transactional
    public Optional<FileImageVectorEntity> claimForProcessing(String uid) {
        Optional<FileImageVectorEntity> optional = repository.findByUid(uid).filter(e -> !e.isDeleted());
        if (optional.isEmpty()) {
            return Optional.empty();
        }
        FileImageVectorEntity entity = optional.get();
        ImageVectorStatusEnum status = entity.statusEnum();
        if (status != ImageVectorStatusEnum.NEW && status != ImageVectorStatusEnum.ERROR) {
            return Optional.empty();
        }
        entity.setStatus(ImageVectorStatusEnum.PROCESSING.name());
        entity.setErrorMessage(null);
        entity.setLastProcessedAt(BdDateUtils.now());
        return Optional.of(repository.save(entity));
    }

    @Transactional(readOnly = true)
    public Optional<FileImageVectorEntity> findByUid(String uid) {
        return repository.findByUid(uid).filter(entity -> !entity.isDeleted());
    }

    /** 只有确认写入目标索引后才调用；回填实际维度与稳定文档 ID。 */
    @Transactional
    public void markSuccess(String uid, String docId, int dimensions) {
        markSuccess(uid, docId, dimensions, null, null);
    }

    @Transactional
    public boolean markSuccess(String uid, String docId, int dimensions, String contentVersion, String mimeType) {
        FileImageVectorEntity entity = require(uid);
        if (entity.statusEnum() == ImageVectorStatusEnum.CANCELLED) {
            return false;
        }
        entity.setStatus(ImageVectorStatusEnum.SUCCESS.name());
        entity.setDocId(docId);
        entity.setDimensions(dimensions);
        if (StringUtils.hasText(contentVersion)) {
            entity.setContentVersion(contentVersion);
        }
        if (StringUtils.hasText(mimeType)) {
            entity.setMimeType(mimeType);
        }
        entity.setErrorMessage(null);
        entity.setLastProcessedAt(BdDateUtils.now());
        repository.save(entity);
        return true;
    }

    @Transactional
    public void markError(String uid, String reason) {
        FileImageVectorEntity entity = require(uid);
        if (entity.statusEnum() == ImageVectorStatusEnum.CANCELLED) {
            return;
        }
        entity.setStatus(ImageVectorStatusEnum.ERROR.name());
        entity.setErrorMessage(StringUtils.hasText(reason) ? reason : "Unknown error");
        entity.setRetryCount(entity.getRetryCount() == null ? 1 : entity.getRetryCount() + 1);
        entity.setLastProcessedAt(BdDateUtils.now());
        repository.save(entity);
    }

    /** 文件替换后使旧任务失效：作废未完成任务；SUCCESS 任务需要先删向量再标记，由调用方负责。 */
    @Transactional
    public int cancelActive(String uploadUid) {
        return repository.cancelActiveByUploadUid(uploadUid, ACTIVE_STATUSES, ImageVectorStatusEnum.CANCELLED.name());
    }

    @Transactional
    public int cancelAll(String uploadUid, String kbUid) {
        return repository.cancelAllByUploadUidAndKbUid(uploadUid, kbUid, ImageVectorStatusEnum.CANCELLED.name());
    }

    @Transactional
    public int cancelAllByKbUid(String kbUid) {
        return repository.cancelAllByKbUid(kbUid, ImageVectorStatusEnum.CANCELLED.name());
    }

    @Transactional
    public void cancel(String uid) {
        FileImageVectorEntity entity = require(uid);
        entity.setStatus(ImageVectorStatusEnum.CANCELLED.name());
        repository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<FileImageVectorEntity> findByUploadUid(String uploadUid) {
        return repository.findByUploadUidAndDeletedFalse(uploadUid);
    }

    @Transactional(readOnly = true)
    public List<FileImageVectorEntity> findByUploadUidAndKbUid(String uploadUid, String kbUid) {
        return repository.findByUploadUidAndKbUidAndDeletedFalse(uploadUid, kbUid);
    }

    @Transactional(readOnly = true)
    public List<FileImageVectorEntity> findByKbUidAndSpaceTag(String kbUid, String spaceTag) {
        return repository.findByKbUidAndSpaceTagAndDeletedFalse(kbUid, spaceTag);
    }

    @Transactional(readOnly = true)
    public List<FileImageVectorEntity> findByKbUid(String kbUid) {
        return repository.findByKbUidAndDeletedFalse(kbUid);
    }

    @Transactional(readOnly = true)
    public List<FileImageVectorEntity> findPending(int limit) {
        List<FileImageVectorEntity> pending = repository.findByStatusAndDeletedFalse(ImageVectorStatusEnum.NEW.name());
        return pending.size() > limit ? pending.subList(0, limit) : pending;
    }

    private FileImageVectorEntity require(String uid) {
        return repository.findByUid(uid)
                .filter(e -> !e.isDeleted())
                .orElseThrow(() -> new IllegalArgumentException("Image vector task not found: " + uid));
    }
}
