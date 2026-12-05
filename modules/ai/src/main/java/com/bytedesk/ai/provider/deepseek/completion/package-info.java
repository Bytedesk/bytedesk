/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:55:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek FIM（Fill In the Middle）补全子包。
 *
 * <p>
 * 通过 {@code RestClient} 直调 {@code POST /beta/completions}（不经过 Spring AI）——服务地址带
 * {@code /beta} 前缀，与 Chat Completions 的根路径不同；{@code DeepseekUrlUtils} 不补版本段，
 * 由本包自行拼接 {@code /beta/completions}。响应为 {@code text_completion} 对象（{@code choices[].text}）。
 * 流式为纯 {@code data:} 帧（无 {@code event:} 名），<b>以 {@code data: [DONE]} 结尾</b>
 * （官方行为，与 Responses / Messages 不同），本服务原样透传并在其后关闭上游。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/api/create-completion/
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.completion;

import org.jspecify.annotations.NullMarked;
