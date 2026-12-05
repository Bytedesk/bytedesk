/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Volcengine Ark multimodal understanding package: image / video / document / audio analysis via the Responses API.
 *
 * 火山引擎方舟 多模态理解 子包，负责对图片、视频、PDF 文档、音频及其任意混合输入进行语义理解，
 * 基于方舟官方 SDK（ark-runtime）的 Responses API（{@code POST /api/v3/responses}）与 Files API（{@code /api/v3/files}）。
 *
 * <p>输入源支持三种：Files API 上传后的 {@code file_id}（推荐，最大 512 MB）、Base64 data URL、公网 URL。</p>
 *
 * <ul>
 * <li>图片理解：https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding</li>
 * <li>视频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding</li>
 * <li>文档理解：https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding</li>
 * <li>音频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding</li>
 * </ul>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.understanding;

import org.jspecify.annotations.NullMarked;
