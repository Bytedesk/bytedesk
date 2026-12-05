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
 * DashScope 原生语音识别（规划 N1 / N2 / N5）：
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrService} —— Qwen-Audio-ASR，{@code POST /services/aigc/multimodal-generation/generation}，同步 + SSE；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAsrFiletransService} —— 录音文件异步转写，{@code POST /services/audio/asr/transcription} + {@code GET /tasks/{id}}；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeCaptionerService} —— 音频打标（同 transcription 端点，{@code input.file_url} 单数）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.asr.DashscopeAudioTaskOwnership} —— 异步任务归属账本（内存态）。</li>
 * </ul>
 *
 * <p>入口 {@code /api/v1/aliyun/dashscope/asr}、{@code /asr/filetrans[/tasks/{id}]}、{@code /audio/captioner[/tasks/{id}]}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import org.jspecify.annotations.NullMarked;
