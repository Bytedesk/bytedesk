/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai response package: the Responses-protocol API of the Zhipuai open platform.
 *
 * 智谱 Response API 子包，提供独立的 Responses 协议（与对话补全不同的端点 / 对象模型 / 流式事件）：
 * 创建 Response（同步 JSON 或 SSE 流式）、查询 Response、分页查询输入项列表、删除 Response，
 * 支持文本 / 图片 / 文件输入、函数 / 命名空间 / 自定义 / 联网搜索工具、深度思考配置，
 * 以及通过 {@code store + previous_response_id} 实现的服务端多轮。
 *
 * <p>
 * 基址为 {@code https://open.bigmodel.cn/api/v1}（不是对话补全的 {@code /api/paas/v4}），
 * 通过 {@code spring.ai.zhipuai.response.base-url} 配置并经
 * {@code ZhipuaiResponseUrlUtils#normalizeBaseUrl} 规范化；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。z-ai-sdk（0.3.5）未封装 Response API，故本包通过
 * {@code RestClient} 直接调用开放平台。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 * https://docs.bigmodel.cn/cn/guide/develop/responses/introduction
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.response;

import org.jspecify.annotations.NullMarked;
