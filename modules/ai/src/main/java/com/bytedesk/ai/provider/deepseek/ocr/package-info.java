/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek OCR 子包：识别 PDF、Word、PowerPoint 文档或图片中的文字，按页返回。
 *
 * <p>
 * 通过 {@code RestClient} multipart 直调 {@code POST /v1/tools/ocr}（不经过 Spring AI）。
 * 官方要求 {@code purpose} 排在 {@code file} 之前。文件<b>不会</b>存入 Files API，也不会交给对话模型；
 * 如需让模型基于文档问答，应使用 Files API（{@code purpose=text_recognition} 上传后引用 {@code file_id}）。
 * 限制：≤100 MiB、≤1000 页、上传 ≤120 s、总时长 ≤180 s。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/ocr
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.ocr;

import org.jspecify.annotations.NullMarked;
