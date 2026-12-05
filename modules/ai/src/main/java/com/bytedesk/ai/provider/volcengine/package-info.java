/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-04-29 10:17:01
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-04-29 10:17:08
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
/**
 * 火山引擎 AI 服务提供者集成包，包含与 Spring AI 框架集成的所有类和配置。
 * 
 * 本包提供了基于火山引擎 API 的 AI 能力集成，主要包括聊天补全、文本生成、FAQ 生成等功能。
 * 
 * <p>主要组件：</p&amp;amp;gt;
 * <ul>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.SpringAIVolcengineService} - 火山引擎 AI 服务实现，提供对话生成、FAQ 生成等核心功能</li>
 *   <li>{@link com.bytedesk.ai.springai.providers.volcengine.SpringAIVolcengineConfig} - 火山引擎 AI 服务配置类，包含 API 密钥和模型设置</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.SpringAIVolcengineChatController} - 火山引擎 AI 服务的REST API 控制器</li>
 *   <li>{@link com.bytedesk.ai.springai.providers.volcengine.VolcengineApi} - 与火山引擎 AI API 交互的底层接口</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.embedding.ArkEmbeddingService} - 多模态向量化（文本 / 图片 / 视频）REST 服务</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.embedding.ArkEmbeddingRestController} - 多模态向量化 REST API 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.understanding.ArkUnderstandingService} - 多模态理解（图片 / 视频 / 文档 / 音频）服务</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.understanding.ArkUnderstandingRestController} - 多模态理解 REST API 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.response.ArkResponseService} - Responses API 服务：文本生成 / 多轮上下文 / 深度思考 / 工具调用 / 结构化输出 / 上下文编辑 / 流式</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.response.ArkResponseController} - Responses API REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.tool.ArkToolService} - 工具调用服务：自定义函数 / 联网搜索 / 图像处理 / 私域知识库 / MCP / 豆包助手</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.tool.ArkToolController} - 工具调用 REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.AbstractArkApiService} - SDK 类子包 Service 基类（共享 ArkApi / API Key 可用性）</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.file.ArkFileService} - Files API：上传（multipart / url）/ 查询 / 分页列表 / 删除 / 轮询 active</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.file.ArkFileController} - Files API REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.tokenization.ArkTokenizationService} - 分词 API：token id + 字符偏移</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.tokenization.ArkTokenizationController} - 分词 REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.decision.ArkDecisionService} - 决策评估 System One API（beta）：noul / choice / score，支持多模态 state</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.decision.ArkDecisionController} - 决策评估 REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkModelService} - 模型目录查询 + 管控面 OpenAPI（AK/SK V4 签名）</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkOpenApiClient} - 管控面 OpenAPI V4 签名客户端（纯 JDK 加密）</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.model.ArkModelController} - 模型查询 REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.agent.ArkAgentService} - Managed Agents：Agent / Session（含事件流 SSE）/ Vault / Memory / Skill / Environment</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.agent.ArkAgentController} - Managed Agents REST 控制器</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService} - 豆包端到端实时语音（Seeduplex 全双工 / Seed-Realtime 音视频）：会话配置构造、事件校验、下行解析与播放状态机</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeWebSocketHandler} - Realtime WebSocket 桥接（注入 X-Api-Key，原样转发 JSON 文本帧）</li>
 *   <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeController} - Realtime REST 辅助接口（session 载荷 / 事件目录 / 校验 / 状态）</li>
 * </ul>
 * 
 * <p>使用方法：</p>
 * <p>通过在应用配置中设置 spring.ai.volcengine.chat.enabled=true 启用火山引擎 AI 服务。
 * 服务支持动态配置模型参数，包括温度(temperature)、top-p值等，可以根据不同机器人配置动态调整模型行为。</p>
 * 
 * <p>支持的功能：</p>
 * <ul>
 *   <li>同步和异步文本生成</li>
 *   <li>流式响应处理（SSE）</li>
 *   <li>自动 FAQ 对生成</li>
 *   <li>多模态向量化（文本 / 图片 / 视频，稠密 / 稀疏 / 多向量）</li>
 *   <li>多模态理解（图片 / 视频 / 文档 / 音频，Responses API）</li>
 *   <li>Responses API（文本生成 / 多轮上下文 / 深度思考 / 工具调用 / 结构化输出 / 上下文编辑 / 流式）</li>
 *   <li>工具调用（自定义函数 / 联网搜索 / 图像处理 / 私域知识库搜索 / 云部署 MCP / 豆包助手）</li>
 *   <li>服务健康检查</li>
 * </ul>
 *
 * @author bytedesk.com
 * @see com.bytedesk.ai.service.BaseSpringAIService
 * @since 1.0.0
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine;

import org.jspecify.annotations.NullMarked;
