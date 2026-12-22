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

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FileImageVectorRepository extends JpaRepository<FileImageVectorEntity, Long>, JpaSpecificationExecutor<FileImageVectorEntity> {

    Optional<FileImageVectorEntity> findByUid(String uid);

    Optional<FileImageVectorEntity> findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse(String uploadUid, String kbUid, String spaceTag);

    List<FileImageVectorEntity> findByUploadUidAndDeletedFalse(String uploadUid);

    List<FileImageVectorEntity> findByUploadUidAndKbUidAndDeletedFalse(String uploadUid, String kbUid);

    List<FileImageVectorEntity> findByKbUidAndDeletedFalse(String kbUid);

    List<FileImageVectorEntity> findByStatusAndDeletedFalse(String status);

    boolean existsByUploadUidAndKbUidAndSpaceTag(String uploadUid, String kbUid, String spaceTag);

    /** 读取某知识库在某向量空间下的所有任务，用于候选索引构建时盘点。 */
    List<FileImageVectorEntity> findByKbUidAndSpaceTagAndDeletedFalse(String kbUid, String spaceTag);

    /** 文件/知识库删除后作废未完成任务，防止旧任务重放复活；SUCCESS 的清理由删除流程显式删除向量后再标记。 */
    @Modifying
    @Query("update FileImageVectorEntity v set v.status = :cancelled, v.updatedAt = CURRENT_TIMESTAMP "
            + "where v.uploadUid = :uploadUid and v.deleted = false and v.status in :activeStatuses")
    int cancelActiveByUploadUid(@Param("uploadUid") String uploadUid,
            @Param("activeStatuses") Collection<String> activeStatuses,
            @Param("cancelled") String cancelled);

    @Modifying
    @Query("update FileImageVectorEntity v set v.status = :cancelled, v.updatedAt = CURRENT_TIMESTAMP "
            + "where v.uploadUid = :uploadUid and v.kbUid = :kbUid and v.deleted = false "
            + "and v.status <> :cancelled")
    int cancelAllByUploadUidAndKbUid(@Param("uploadUid") String uploadUid, @Param("kbUid") String kbUid,
            @Param("cancelled") String cancelled);

    @Modifying
    @Query("update FileImageVectorEntity v set v.status = :cancelled, v.updatedAt = CURRENT_TIMESTAMP "
            + "where v.kbUid = :kbUid and v.deleted = false and v.status <> :cancelled")
    int cancelAllByKbUid(@Param("kbUid") String kbUid, @Param("cancelled") String cancelled);
}
