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
 * Moonshot hosted-agent package: Kimi Hosted Agents (Agent + Environment + Session + event stream + artifacts).
 *
 * Kimi 托管智能体子包，封装官方 Hosted Agents REST API（{@code kimi-api-version: 2026-09-01-beta}）：
 * 智能体的创建 / 列出 / 更新（不可变版本）/ 归档 / 版本历史；执行环境的创建 / 列出 / 更新 / 归档 / 删除；
 * 会话的创建 / 列出 / 更新 / 归档 / 删除；事件的发送（user.message / user.interrupt）、历史分页、
 * SSE 实时流（支持 cursor / Last-Event-ID 断线续读）；产物列表与下载；会话文件系统浏览与下载；
 * 会话资源（文件）绑定与解绑。
 *
 * <p>
 * 基址为 {@code https://api.moonshot.cn/v1}，通过 {@code spring.ai.moonshot.hosted-agent.base-url} 配置并经
 * {@code MoonshotUrlUtils#normalizeBaseUrl} 规范化；api-key 优先 {@code spring.ai.moonshot.hosted-agent.api-key}，
 * 为空时回退 {@code spring.ai.moonshot.api-key}。除 {@code /v1/files*} 外所有端点都要求版本头。
 * 响应体按原始 JSON 透传，便于对照官方文档调试。
 * </p>
 *
 * https://platform.kimi.com/docs/hosted-agents/overview
 * https://platform.kimi.com/docs/hosted-agents/quickstart
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.moonshot.hostedagent;

import org.jspecify.annotations.NullMarked;
