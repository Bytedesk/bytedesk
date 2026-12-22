/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-05-11 18:25:55
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-06-20 12:52:47
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.embedding_settings;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface EmbeddingSettingsRepository extends JpaRepository<EmbeddingSettingsEntity, Long>, JpaSpecificationExecutor<EmbeddingSettingsEntity> {

    Optional<EmbeddingSettingsEntity> findByUid(String uid);

    Boolean existsByUid(String uid);

    Optional<EmbeddingSettingsEntity> findByNameAndLevelAndTypeAndDeletedFalse(String name, String level, String type);

    Optional<EmbeddingSettingsEntity> findByNameAndOrgUidAndTypeAndDeletedFalse(String name, String orgUid, String type);

    Optional<EmbeddingSettingsEntity> findFirstByLevelAndTypeAndDefaultSettingsTrueAndEnabledTrueAndDeletedFalse(String level, String type);

    Optional<EmbeddingSettingsEntity> findFirstByOrgUidAndTypeAndDefaultSettingsTrueAndEnabledTrueAndDeletedFalse(String orgUid, String type);

    Optional<EmbeddingSettingsEntity> findFirstByLevelAndTypeAndEmbeddingModeAndMultimodalActiveTrueAndEnabledTrueAndDeletedFalse(
            String level, String type, String embeddingMode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EmbeddingSettingsEntity e where e.level = :level and e.type = :type "
            + "and e.embeddingMode = :embeddingMode and e.deleted = false")
    List<EmbeddingSettingsEntity> lockMultimodalSettings(@Param("level") String level,
            @Param("type") String type, @Param("embeddingMode") String embeddingMode);

    // Boolean existsByPlatform(String platform);
}
