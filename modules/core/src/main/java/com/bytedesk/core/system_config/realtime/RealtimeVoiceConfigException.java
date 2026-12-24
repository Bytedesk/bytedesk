/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-23 15:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *  Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.system_config.realtime;

/**
 * 实时语音配置不可用（解密失败、上游地址非法、加密器缺失等）。
 * 消费方必须以此拒绝连接，不得回退到不可信值。
 */
public class RealtimeVoiceConfigException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RealtimeVoiceConfigException(String message) {
        super(message);
    }
}
