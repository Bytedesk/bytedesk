/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:51:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai ocr package: image text recognition via the Zhipuai open platform.
 *
 * 智谱 OCR 子包，负责上传图片并调用 OCR 接口进行文字识别（当前支持手写体识别），
 * 返回每行文本、坐标与置信度，支持中 / 英 / 日 / 韩 / 法等 20+ 种语言，
 * 适用于手写稿件解析、文档数字化、图片文字抽取等场景。
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code HandwritingOcrUploadReq} 只接受本地文件路径，无法直接接收内存中的
 * 上传字节流，因此本包通过 {@code RestClient} 以 multipart 直接调用
 * <pre>
 * POST {base-url}/files/ocr
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.ocr;

import org.jspecify.annotations.NullMarked;
