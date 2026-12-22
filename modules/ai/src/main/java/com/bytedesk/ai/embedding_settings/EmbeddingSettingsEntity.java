/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-05-11 18:14:28
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-06-04 15:35:31
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.embedding_settings;

import com.bytedesk.core.base.BaseEntity;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.constant.TypeConsts;
import com.bytedesk.core.llm.LlmDefaults;
import com.bytedesk.core.llm.LlmProviderConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
// import jakarta.persistence.EntityListeners;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * Database Table: bytedesk_core_embedding_settings
 * Purpose: Stores platform-scoped embedding provider/model credentials and vector store settings.
 */
@Entity
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
// @EntityListeners({EmbeddingSettingsEntityListener.class})
@Table(name = "bytedesk_core_embedding_settings")
public class EmbeddingSettingsEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String name;

    @Builder.Default
    private String description = I18Consts.I18N_DESCRIPTION;

    @Builder.Default
    @Column(name = "embedding_settings_type")
    private String type = EmbeddingSettingsTypeEnum.KBASE.name();

    @Builder.Default
    @Column(name = "provider_type")
    private String provider = LlmProviderConstants.DASHSCOPE;

    @Builder.Default
    @Column(name = "model_name")
    private String model = LlmDefaults.DEFAULT_EMBEDDING_MODEL;

    @Builder.Default
    @Column(name = "embedding_mode", nullable = false)
    private String embeddingMode = EmbeddingModeEnum.TEXT.name();

    private String baseUrl;

    @Column(columnDefinition = TypeConsts.COLUMN_TYPE_TEXT)
    private String apiKey;

    @Builder.Default
    private Integer dimensions = 1024;

    @Builder.Default
    @Column(name = "vector_store_type")
    private String vectorStoreType = "elasticsearch";

    @Builder.Default
    @Column(name = "vector_store_index_name")
    private String vectorStoreIndexName = "bytedesk_vs_index";

    @Builder.Default
    @Column(name = "vector_store_dimensions")
    private Integer vectorStoreDimensions = 1024;

    @Builder.Default
    @Column(name = "is_default")
    private Boolean defaultSettings = false;

    @Builder.Default
    @Column(name = "is_enabled")
    private Boolean enabled = true;

    /**
     * 多模态配置的生效标记（规划 §4.1 最小激活门控）。与 {@code defaultSettings} 独立：
     * TEXT 默认配置服务文本检索，激活的 MULTIMODAL 配置服务图片向量写入与检索；同一时刻最多一条激活。
     */
    @Builder.Default
    @Column(name = "is_multimodal_active", nullable = false)
    private Boolean multimodalActive = false;

}
