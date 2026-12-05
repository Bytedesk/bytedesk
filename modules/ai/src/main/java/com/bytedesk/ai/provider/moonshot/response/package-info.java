/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Moonshot response package: the OpenAI Responses-compatible API of the Kimi open platform.
 *
 * Kimi Responses API 子包，提供 OpenAI Responses 兼容协议：创建 Response（同步 JSON 或 SSE 流式），
 * 支持文本 / 图片输入、函数 / 自定义（apply_patch）/ 命名空间 / 联网搜索工具、推理强度、
 * JSON Schema 结构化输出与上下文缓存。
 *
 * <p>
 * 基址为 {@code https://api.moonshot.cn/v1}，通过 {@code spring.ai.moonshot.base-url} 配置并经
 * {@code MoonshotUrlUtils#normalizeBaseUrl} 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * 与智谱 / OpenAI 不同，Kimi Responses 仅有创建端点，{@code store} 固定为 false，
 * 多轮需调用方把上一轮 {@code output} 原样追加到下一轮 {@code input}。
 * </p>
 *
 * https://platform.kimi.com/docs/api/responses
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.moonshot.response;

import org.jspecify.annotations.NullMarked;
