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
 * DashScope 原生重排（E5）：{@code POST /api/v1/services/rerank/text-rerank/text-rerank}，
 * {@code DashscopeRerankResponse} 透传 {@code output.results[]} 与 {@code usage}。
 *
 * <p>入口 {@code POST /api/v1/aliyun/dashscope/reranks}。OpenAI 兼容重排见 {@code openai/rerank}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.rerank;

import org.jspecify.annotations.NullMarked;
