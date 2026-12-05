/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek 工具子包：独立的网页搜索（{@code POST /v1/tools/search}）与网页抓取
 * （{@code POST /v1/tools/fetch}）REST 服务。
 *
 * <p>
 * 这两个是<b>独立 HTTP 接口</b>，按成功请求次数计费；与对话补全请求内声明的托管工具
 * {@code deepseek_web_search} / {@code deepseek_read_url} 是两条不同链路，后者由
 * {@code DeepSeekChatModel} 处理，不在本包范围。
 * </p>
 * <p>
 * 通过 {@code RestClient} 直调，不经过 Spring AI；base-url / api-key 复用
 * {@code spring.ai.deepseek.base-url} / {@code spring.ai.deepseek.api-key}，也可按请求传
 * {@code providerUid} 使用后台配置的 provider。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/search
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.tool;

import org.jspecify.annotations.NullMarked;
