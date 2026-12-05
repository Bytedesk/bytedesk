/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-09-25 13:50:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-17 12:26:25
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.llm_provider;

import com.bytedesk.core.base.BaseRequest;
import com.bytedesk.core.constant.BytedeskConsts;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
public class LlmProviderRequest extends BaseRequest {

    private static final long serialVersionUID = 1L;
    
    private String nickname;

    // https://cdn.weiyuai.cn/assets/images/llm/model/baichuan.png
    private String logo;
    //
    @Builder.Default
    private String description = BytedeskConsts.EMPTY_STRING;

    // private String type;

    /**
     * 对话接口 API 风格：CHAT_COMPLETIONS / RESPONSES。
     * 刻意保持 null 默认：create 时归一为 CHAT_COMPLETIONS；update 时 null 保留数据库现值。
     */
    private String apiStyle;

    //
    private String baseUrl;
    private String apiKey;
    private String webUrl;
    // 官方模型列表文档地址
    private String modelListUrl;

    // 关联的Coze Bot
    private String cozeBotId;

    // 关联的Ragflow Chat
    private String ragflowType; // chat or agent
    private String ragflowId; // chatId or agentId
    
    // 
    private String status;

    private Boolean enabled;    

    private Boolean systemEnabled;
}
