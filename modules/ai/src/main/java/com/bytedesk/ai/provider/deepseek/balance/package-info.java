/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek 余额查询子包：查询账户是否有余额可供 API 调用，以及各币种的总额 / 赠金 / 充值余额。
 *
 * <p>
 * 通过 {@code RestClient} 直调 {@code GET /user/balance}（不经过 Spring AI）。
 * 官方金额字段为字符串（如 {@code "110.00"}），{@link com.bytedesk.ai.provider.deepseek.balance.DeepseekBalanceResponse}
 * 保持字符串不做数值解析。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/api/get-user-balance/
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.balance;

import org.jspecify.annotations.NullMarked;
