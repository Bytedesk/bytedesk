/**
 * DeepSeek AI 服务提供者集成包，包含与 Spring AI 框架集成的所有类和配置。
 * 
 * 本包提供了基于 DeepSeek API 的 AI 能力集成，主要包括聊天补全、文本生成、FAQ 生成等功能。
 * 
 * <p>主要组件：</p>
 * <ul>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.SpringAIDeepseekService} - DeepSeek AI 服务实现，提供对话生成、FAQ 生成等核心功能</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.SpringAIDeepseekChatConfig} - DeepSeek AI 服务配置类，包含 API 密钥和模型设置</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.SpringAIDeepseekChatController} - DeepSeek AI 服务的REST API 控制器</li>
 * </ul>
 * 
 * <p>使用方法：</p>
 * <p>通过在应用配置中设置 spring.ai.deepseek.chat.enabled=true 启用DeepSeek AI 服务。
 * 服务支持动态配置模型参数，包括温度(temperature)、top-p值等，可以根据不同机器人配置动态调整模型行为。</p>
 * 
 * <p>支持的功能：</p>
 * <ul>
 *   <li>同步和异步文本生成</li>
 *   <li>流式响应处理（SSE）</li>
 *   <li>自动 FAQ 对生成</li>
 *   <li>服务健康检查</li>
 * </ul>
 *
 * <h2>直连 REST 子包（不经 Spring AI）</h2>
 * <p>
 * Chat 之外的官方接口 {@code spring-ai-deepseek} 不覆盖，因此由以下子包通过 {@code RestClient}
 * 直调官方 HTTP 接口实现。共用基础设施：
 * {@link com.bytedesk.ai.provider.deepseek.DeepseekProperties}（复用 {@code spring.ai.deepseek.base-url} / {@code api-key}）、
 * {@link com.bytedesk.ai.provider.deepseek.DeepseekUrlUtils}（只去尾斜杠、剥离误填的 /v1 /beta /anthropic 尾段）、
 * {@link com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver}（可选 {@code providerUid} 覆盖凭据）、
 * {@link com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory}（缓存客户端、Bearer 鉴权、Accept-Encoding: identity、统一错误解析）、
 * {@link com.bytedesk.ai.provider.deepseek.DeepseekApiException}，
 * 以及供 Responses / Messages 共用的 SSE 透传骨架 {@link com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder}
 * （原样转发 {@code event:} / {@code data:} 行、丢弃保活注释、读到终止事件关闭上游、区分正常终止与错误帧终止）。
 * </p>
 * <p>这些接口<b>不受</b> {@code spring.ai.deepseek.chat.enabled} 约束，仅在 {@code bytedesk.debug=true} 时开放，
 * 均支持可选 {@code providerUid} 查询参数。</p>
 * <ul>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.file} - Files API：上传 / 列出 / 查询 / 删除，{@code /deepseek/files}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.tool} - 独立网页搜索 / 抓取，{@code /deepseek/tools/search}、{@code /deepseek/tools/fetch}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.tts} - 语音合成（音频流透传），{@code /deepseek/tools/tts}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.asr} - 语音识别（multipart），{@code /deepseek/tools/asr}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.response} - Responses API（OpenAI 格式，无状态；同步 / SSE），{@code /deepseek/responses}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.message} - Messages API（Anthropic 格式；同步 / SSE），{@code /deepseek/messages}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.model} - 模型列表（含上下文窗口 / 模态 / 推理档位元数据），{@code /deepseek/models}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.balance} - 余额查询（金额保持字符串），{@code /deepseek/user/balance}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.ocr} - OCR（按页识别，multipart），{@code /deepseek/tools/ocr}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.completion} - FIM 补全（{@code /beta/completions}；流式以 {@code [DONE]} 结尾），{@code /deepseek/completions}</li>
 *   <li>{@link com.bytedesk.ai.provider.deepseek.tts.websocket} - TTS WebSocket 桥接（后端注入 Bearer，默认关闭），{@code /ws/deepseek/tts}</li>
 * </ul>
 * <p>规划文档：{@code docs/plans/2026-12-02-deepseek-provider-rest-api-plan.md}。官方侧边栏 16 个接口已全部覆盖。</p>
 *
 * @author bytedesk.com
 * @see com.bytedesk.ai.service.BaseSpringAIService
 * @since 1.0.0
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek;

import org.jspecify.annotations.NullMarked;
