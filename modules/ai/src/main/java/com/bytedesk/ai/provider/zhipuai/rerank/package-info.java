/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:17:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai rerank package: text reranking via the Zhipuai open platform.
 *
 * 智谱 文本重排序（Rerank）子包，负责对候选文本按与 query 的相关性打分并降序返回，
 * 适用于智能问答、信息检索、知识库 chunk_rerank 等场景。
 *
 * <p>
 * z-ai-sdk（0.3.5）尚未封装 rerank 接口，因此本包通过 {@code RestClient} 直接调用
 * <pre>
 * POST {base-url}/rerank
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.rerank;

import org.jspecify.annotations.NullMarked;
