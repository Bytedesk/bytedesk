/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek 语音识别（ASR）子包：把音频文件整段上传并一次返回完整转写文本。
 *
 * <p>
 * 通过 {@code RestClient} multipart 直调（不经过 Spring AI）：
 * </p>
 * <pre>
 * POST {base-url}/v1/tools/asr   multipart/form-data（仅 file 字段）
 * Authorization: Bearer {api-key}
 * </pre>
 * 官方限制：16 位 PCM WAV（8k~48k）或 Ogg Opus，单 / 双声道（双声道只识别左声道），
 * ≤8 MiB、≤120 秒、上传 ≤10 分钟；语种自动识别。WAV 在本地按头部预校验（PCM、位深、采样率、时长），
 * Opus 交给上游判断。不支持流式识别。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/asr
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.asr;

import org.jspecify.annotations.NullMarked;
