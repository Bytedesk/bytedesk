/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Moonshot tools package: web search (Basic / Pro), page fetch, model listing, token estimation and balance.
 *
 * Kimi 工具接口子包，封装开放平台除对话补全 / Responses / Files / Batch 外的辅助接口：
 * 联网搜索 Basic（/v1/tools/search）、联网搜索 Pro（/v1/tools/search_pro，支持站点与时间范围约束）、
 * 网页抓取（/v1/tools/fetch，返回 Markdown 正文）、列出模型（/v1/models）、
 * 计算 Token（/v1/tokenizers/estimate-token-count）与查询余额（/v1/users/me/balance）。
 *
 * <p>
 * 基址为 {@code https://api.moonshot.cn/v1}，通过 {@code spring.ai.moonshot.base-url} 配置并经
 * {@code MoonshotUrlUtils#normalizeBaseUrl} 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * </p>
 *
 * https://platform.kimi.com/docs/api/overview
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.moonshot.tools;

import org.jspecify.annotations.NullMarked;
