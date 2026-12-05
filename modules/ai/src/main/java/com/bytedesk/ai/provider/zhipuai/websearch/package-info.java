/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai websearch package: web search via the Zhipuai open platform.
 *
 * 智谱 网络搜索（Web Search）子包，负责调用智谱 Web Search API 获取结构化搜索结果
 * （标题 / URL / 摘要 / 网站名称 / 图标 / 发布时间等），支持多引擎、意图识别、域名与时间范围过滤，
 * 适用于智能问答、信息检索、Agent 联网工具等场景。
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code WebSearchRequest} 缺少官方文档中必填的 {@code search_intent} 字段，
 * 因此本包通过 {@code RestClient} 直接调用
 * <pre>
 * POST {base-url}/web_search
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.websearch;

import org.jspecify.annotations.NullMarked;
