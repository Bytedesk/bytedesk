/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Volcengine Ark multimodal embedding package: text / image / video vectorization via the Ark REST API.
 *
 * 火山引擎方舟 多模态向量化（Doubao-embedding-vision）子包，负责将文本、图片、视频及其混合输入
 * 转换为统一的向量表示，支持稠密向量（默认）、稀疏向量与多向量输出，适用于跨模态检索、
 * 文搜图 / 图搜图 / 图文混合搜索及知识库 RAG 场景。
 *
 * <p>
 * 方舟官方 Java SDK（ark-runtime）尚未封装 {@code /embeddings/multimodal} 接口，
 * 因此本包通过 {@code RestClient} 直接调用
 * <pre>
 * POST {base-url}/embeddings/multimodal
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.volcengine.base-url} /
 * {@code spring.ai.volcengine.api-key}（可由 {@code spring.ai.volcengine.embedding.api-key} 覆盖）。
 * </p>
 *
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.embedding;

import org.jspecify.annotations.NullMarked;
