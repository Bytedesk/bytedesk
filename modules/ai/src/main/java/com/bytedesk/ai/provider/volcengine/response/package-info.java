/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Volcengine Ark Responses API package: text generation, multi-turn context, deep thinking, tool calling,
 * structured output, context editing, SSE streaming (lifecycle / tool / transcription / error events)
 * and response management (retrieve / list input items / delete).
 *
 * 火山引擎方舟 Responses API 子包，基于方舟官方 SDK（ark-runtime）的
 * {@code POST /api/v3/responses}（同步 / 流式）、{@code GET|DELETE /api/v3/responses/{id}}、
 * {@code GET /api/v3/responses/{id}/input_items}。
 *
 * <p>覆盖能力：文本生成、多轮上下文（previous_response_id）、深度思考（thinking / reasoning.effort）、
 * 工具调用（Function Calling 两轮交互）、结构化输出（text.format json_object / json_schema）、
 * 上下文编辑（context_management，beta）、流式输出（SSE，含生命周期 / 工具调用 / 语音转写 / 错误事件）、
 * 响应查询 / 输入项列表 / 删除（窗口截断）。</p>
 *
 * <ul>
 * <li>创建：https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api</li>
 * <li>详情：https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api</li>
 * <li>输入项列表：https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api</li>
 * <li>删除：https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api</li>
 * <li>生命周期：https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle</li>
 * <li>Output Item 与文本回答：https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text</li>
 * <li>工具调用事件：https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools</li>
 * <li>语音转写与错误事件：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors</li>
 * <li>迁移：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-migration</li>
 * <li>文本生成：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-text-generation</li>
 * <li>深度思考：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-deep-thinking</li>
 * <li>工具调用：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-tool-calling</li>
 * <li>结构化输出：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-structured-output</li>
 * <li>上下文编辑：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-context-editing</li>
 * </ul>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.response;

import org.jspecify.annotations.NullMarked;
