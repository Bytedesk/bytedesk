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
 * Moonshot batch package: the OpenAI Batch-compatible API of the Kimi open platform.
 *
 * Kimi 批处理任务子包，提供 OpenAI {@code /v1/batches} 兼容的异步批量推理：创建批处理任务、
 * 列出批处理任务、获取任务详情与进度、取消任务。
 *
 * <p>
 * 基址为 {@code https://api.moonshot.cn/v1}，通过 {@code spring.ai.moonshot.base-url} 配置并经
 * {@code MoonshotUrlUtils#normalizeBaseUrl} 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * 与 OpenAI 的差异：{@code completion_window} 为必填（12h–7d 语义化格式），列表不返回
 * first_id / last_id。
 * </p>
 *
 * https://platform.kimi.com/docs/api/batch-create
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.moonshot.batch;

import org.jspecify.annotations.NullMarked;
