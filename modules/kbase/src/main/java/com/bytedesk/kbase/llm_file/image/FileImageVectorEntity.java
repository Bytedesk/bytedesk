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

import java.time.ZonedDateTime;

import org.jspecify.annotations.Nullable;

import com.bytedesk.core.base.BaseEntity;
import com.bytedesk.core.constant.TypeConsts;
import com.bytedesk.core.utils.BdDateUtils;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * Database Table: bytedesk_kbase_file_image_vector
 * Purpose: 知识库独立图片在某个向量空间下的向量索引任务与结果元数据。
 *
 * <p>幂等键：{@code (upload_uid, kb_uid, space_tag)} 由数据库唯一约束保证；
 * {@code upload_uid} / {@code kb_uid} 以字符串保存，不建跨表外键，与 {@code FileEntity.upload} 的宽松关联一致。
 * 文件内容版本（{@link #contentVersion}）参与 spaceTag 以外的记录定位：同一图片被替换后 contentVersion 变化，
 * 但 (uploadUid, kbUid, spaceTag) 唯一约束保证旧任务被标记重做而不是并存。</p>
 */
@Entity
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bytedesk_kbase_file_image_vector", indexes = {
        @Index(name = "idx_kbase_file_image_vector_status", columnList = "status,is_deleted"),
        @Index(name = "idx_kbase_file_image_vector_kb", columnList = "kb_uid,is_deleted")
})
public class FileImageVectorEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 对应 {@code bytedesk_core_upload.uuid}；以授权上传记录为准，不信任 FileEntity.fileUrl。 */
    @Column(name = "upload_uid", nullable = false, length = 64)
    private String uploadUid;

    /** 所属知识库。 */
    @Column(name = "kb_uid", nullable = false, length = 64)
    private String kbUid;

    /** 对应的文件记录（OCR 与向量复用同一文件记录时的关联）。 */
    @Nullable
    @Column(name = "file_uid", length = 64)
    private String fileUid;

    /** 向量空间标识（provider/model/dimensions/spaceTag），同一索引只能存放相同标识的数据。 */
    @Column(name = "space_tag", nullable = false, length = 255)
    private String spaceTag;

    /** 图片内容版本（例如存储对象的 size+lastModified 或内容哈希），用于识别文件替换。 */
    @Nullable
    @Column(name = "content_version", length = 128)
    private String contentVersion;

    /** 经校验的真实图片 MIME（由内容探测，不信任扩展名）。 */
    @Nullable
    @Column(name = "mime_type", length = 64)
    private String mimeType;

    /** 写入向量库后的稳定文档 ID（一次入库对应一个稳定 ID，更新走 upsert）；成功前为 null。 */
    @Nullable
    @Column(name = "doc_id", length = 128)
    private String docId;

    @Builder.Default
    @Column(name = "status", nullable = false, length = 32)
    private String status = ImageVectorStatusEnum.NEW.name();

    @Column(columnDefinition = TypeConsts.COLUMN_TYPE_TEXT)
    private String errorMessage;

    /** 实际写入的向量维度，成功后回填，便于比对索引 mapping。 */
    private Integer dimensions;

    @Builder.Default
    private Integer retryCount = 0;

    private ZonedDateTime lastProcessedAt;

    @Builder.Default
    private ZonedDateTime createdAtTask = BdDateUtils.now();

    public ImageVectorStatusEnum statusEnum() {
        return ImageVectorStatusEnum.fromValue(status);
    }

    public boolean isTerminal() {
        return statusEnum().isTerminal();
    }
}
