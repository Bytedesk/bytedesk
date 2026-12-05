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

/**
 * 上传扩展名策略模式
 */
public enum ExtensionPolicyMode {
    /** 仅放行 allowedExtensions，其余一律拒绝（默认） */
    STRICT,
    /** 放行但记录将被严格策略拒绝的扩展名，仅用于上线前盘点，不应长期启用 */
    AUDIT
}
