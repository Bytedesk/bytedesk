/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 09:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DashScope 模型管理（E14–E18）：模型列表、限流（QPM / TPM）查询与更新、业务空间模型授权查询与更新。
 *
 * <p>数组型参数（{@code capabilities} / {@code features} / {@code providers} …）必须以<b>重复参数名</b>传递。
 * 更新类接口仅组织管理员可用。{@code finetune} 字段名（{@code finetune} vs {@code fine_tune}）官方文档冲突，尚在核验。</p>
 *
 * <p>入口 {@code /api/v1/aliyun/dashscope/models[/{limits|permissions}]}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.model;

import org.jspecify.annotations.NullMarked;
