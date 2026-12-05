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
 * DashScope 原生翻译：
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationService} —— 文本翻译（E7），{@code POST /api/v1/services/aigc/text-generation/generation}；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeImageTranslationService} —— 图像翻译（E9），{@code POST /api/v1/services/aigc/image2image/image-synthesis}；同步返回 {@code output.image_url}（24h），异步走 {@code GET /tasks/{id}}。</li>
 * </ul>
 *
 * <p>入口 {@code /api/v1/aliyun/dashscope/translations}、{@code /image-translations[/tasks/{taskId}]}。
 * 音视频翻译的 OpenAI 兼容实现见 {@code openai/translation}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.translation;

import org.jspecify.annotations.NullMarked;
