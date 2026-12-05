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
 * DashScope 原生语音合成与音频生成（规划 N3 / N4 / N6）：
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeTtsService} —— Qwen-Audio-TTS 与 CosyVoice 共用 {@code POST /services/audio/tts/SpeechSynthesizer}，按 {@code model} 区分；参数均在 {@code input} 内；同步 + SSE（{@code sentence-synthesis} 音频块透传）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.tts.DashscopeAudioGenerationService} —— {@code qwen-audio-3.1-tts-next} 音频生成（{@code text_prompt} + {@code references}），不支持 opus。</li>
 * </ul>
 *
 * <p>入口 {@code /api/v1/aliyun/dashscope/tts}、{@code /audio/generations}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.tts;

import org.jspecify.annotations.NullMarked;
