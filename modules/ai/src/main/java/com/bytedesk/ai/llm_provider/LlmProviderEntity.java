/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-09-25 13:44:55
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-17 13:54:51
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.llm_provider;

import com.bytedesk.core.base.BaseEntity;
import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.llm.LlmProviderConstants;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

@Entity
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@EntityListeners({ LlmProviderEntityListener.class })
@Table(
    name = "bytedesk_ai_provider",
    indexes = {
        @Index(name = "idx_ai_provider_type_level_deleted_org", columnList = "provider_type, level_type, is_deleted, org_uid")
    }
)
public class LlmProviderEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String nickname;

    // https://cdn.weiyuai.cn/assets/images/llm/model/baichuan.png
    private String logo;
    // 
    @Builder.Default
    private String description = BytedeskConsts.EMPTY_STRING;

    // 使用type代替name
    @Builder.Default
    @Column(name = "provider_type")
    private String type = LlmProviderConstants.ZHIPUAI;

    /**
     * 对话接口 API 风格：CHAT_COMPLETIONS（默认）/ RESPONSES。
     * 描述的是供应商端点协议能力，挂在供应商级别；RESPONSES 对所有 provider 类型开放，
     * 由各 provider service 按 apiStyle 分流到对应厂商的 Responses 端点。
     */
    @Builder.Default
    @Column(name = "api_style", length = 32, nullable = false)
    private String apiStyle = LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name();

    // 原先apiUrl 现在baseUrl
    private String baseUrl;
    
    private String apiKey;

    private String webUrl;

    // 官方模型列表文档地址，方便用户跳转查看可添加的模型，如火山引擎方舟模型列表
    private String modelListUrl;

    // 关联的Coze Bot
    private String cozeBotId;

    // 关联的Ragflow Chat
    private String ragflowType; // chat or agent
    private String ragflowId; // chatId or agentId

    @Builder.Default
    private String status = LlmProviderStatusEnum.DEVELOPMENT.name();

    @Builder.Default
    @Column(name = "is_enabled")
    private Boolean enabled = true;

    // 是否允许租户调用系统API，默认不开启。如果开启了，则租户默认调用系统API
    @Builder.Default
    @Column(name = "is_system_enabled")
    private Boolean systemEnabled = false;

}