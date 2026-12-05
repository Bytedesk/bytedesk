/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek Responses API 子包：以 OpenAI Responses API 格式创建模型响应。
 *
 * <p>
 * 通过 {@code RestClient} 直调 {@code POST /responses}（不经过 Spring AI）。
 * 官方接口<b>无状态</b>：服务端不存储响应与会话，{@code store} / {@code previous_response_id} /
 * {@code background} 等字段被忽略，多轮需客户端在 {@code input} 中回传完整历史。
 * 请求体参数众多且持续迭代，因此以 {@link com.fasterxml.jackson.databind.node.ObjectNode} <b>透传</b>，
 * 仅校验 {@code model} 必填、读写 {@code stream}。
 * </p>
 * <p>
 * 流式响应为语义化 SSE：每条事件带 {@code event:} 名与递增 {@code sequence_number}，
 * 以 {@code response.completed / incomplete / failed} 结束，<b>不发送</b> {@code data: [DONE]}。
 * 本包借助 {@link com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder} 原样透传每一行
 * （含 {@code event:} 名），读到终止事件后关闭上游并完成 {@code SseEmitter}。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/responses_api
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.response;

import org.jspecify.annotations.NullMarked;
