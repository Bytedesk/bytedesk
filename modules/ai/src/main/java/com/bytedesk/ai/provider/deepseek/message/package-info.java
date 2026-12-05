/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek Messages API 子包：以 Anthropic Messages API 格式创建模型响应。
 *
 * <p>
 * 通过 {@code RestClient} 直调 {@code POST /anthropic/v1/messages}（不经过 Spring AI）。
 * 鉴权 {@code Authorization: Bearer}（{@code x-api-key} 亦可，Authorization 优先）；
 * 可选透传 {@code anthropic-version} / {@code anthropic-beta} 请求头。
 * 请求体参数持续迭代，以 {@link com.fasterxml.jackson.databind.node.ObjectNode} <b>透传</b>，
 * 仅校验 {@code model} 与 {@code messages} 必填、读写 {@code stream}。
 * </p>
 * <p>
 * 流式为 {@code message_start → content_block_* → message_delta → message_stop}，期间可能穿插
 * {@code ping} 事件与保活注释，<b>不发送</b> {@code data: [DONE]}。等待生成开始超时时服务端可能发送
 * <b>无名</b> {@code data:{"error":{"message":...}}} 帧后关闭连接：该帧先原样透传给客户端，
 * 随后 emitter 以错误结束（而非静默成功）。在收到 {@code message_stop} 前连接关闭同样视为不完整。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/anthropic_api
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.message;

import org.jspecify.annotations.NullMarked;
