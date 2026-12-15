/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-12-12 12:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-12-12 12:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.springai.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.springai.service.ToolArgumentTestService;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 工具参数增强（Tool Argument Augmenter）测试控制器（HTTP 薄层）
 * <p>
 * 仅负责 HTTP 参数绑定与 {@code bytedesk.debug} 开关校验，真正的增强 Provider 构建、
 * ChatClient 编排与 LLM 调用均委托给 {@link ToolArgumentTestService}。
 * </p>
 *
 * <p>参考 spring-ai-examples 的 tool-argument-augmenter-demo，演示 Spring AI 2.1.0
 * {@code AugmentedToolCallbackProvider} 的完整用法：</p>
 * <ul>
 *   <li>透明向工具 schema 注入 AgentThinking（推理过程 / 置信度 / 记忆笔记）</li>
 *   <li>{@code argumentConsumer} 消费增强参数，用于调试与可观测性</li>
 *   <li>{@code removeExtraArgumentsAfterProcessing(true)} 消费后剥离，工具实现无需改动</li>
 *   <li>{@code SessionAdvisors} 会话记忆 + {@code entity(...)} 结构化输出</li>
 * </ul>
 *
 * <p>注意：</p>
 * <ul>
 *   <li>所有接口受 {@code bytedesk.debug=true} 保护，生产环境返回 unavailable。</li>
 *   <li>使用 Spring AI 原生 {@code deepseekChatModel}（内置 function calling），
 *       通过 {@code @ConditionalOnBean(name="deepseekChatModel")} 守护。</li>
 * </ul>
 *
 * @see ToolArgumentTestService
 */
@Slf4j
@RestController
@RequestMapping("/spring/ai/api/v1/tool-argument")
@RequiredArgsConstructor
@ConditionalOnBean(name = "deepseekChatModel")
public class ToolArgumentTestController {

	private final ToolArgumentTestService toolArgumentTestService;

	private final BytedeskProperties bytedeskProperties;

	// ============================================================
	// 1. 增强参数 + 会话记忆 + 结构化输出（DemoApplication 等价实现）
	// ============================================================

	/**
	 * <p>LLM 调用天气工具时，schema 中已透明注入 AgentThinking，因此返回结果同时包含
	 * 工具结果（result）与 LLM 思考记录（thinking / augmentEvents）。</p>
	 *
	 * <p>调用示例（同一 conversationId 内多轮）：</p>
	 * <pre>
	 *   GET .../chat?message=巴黎天气怎么样&amp;conversationId=augment-demo
	 *   GET .../chat?message=我刚才问的是哪个城市？&amp;conversationId=augment-demo
	 * </pre>
	 *
	 * GET http://127.0.0.1:9003/spring/ai/api/v1/tool-argument/chat?message=巴黎天气怎么样
	 */
	@GetMapping("/chat")
	public ResponseEntity<JsonResult<?>> chat(
			@RequestParam(value = "message", defaultValue = "What is current weather in Paris?") String message,
			@RequestParam(value = "conversationId", defaultValue = "tool-argument-demo") String conversationId) {
		if (!bytedeskProperties.getDebug()) {
			return ResponseEntity.ok(JsonResult.error("Service is not available"));
		}
		try {
			return ResponseEntity
				.ok(JsonResult.success(toolArgumentTestService.augment(message, conversationId)));
		}
		catch (Exception e) {
			log.error("tool-argument chat failed", e);
			return ResponseEntity.ok(JsonResult.error("Failed: " + e.getMessage()));
		}
	}

	// ============================================================
	// 2. 校验增强后的工具 schema（不调用 LLM）
	// ============================================================

	/**
	 * <p>导出增强后的工具定义，直接核对 inputSchema 中多出的
	 * innerThought / confidence / memoryNotes 字段。</p>
	 *
	 * GET http://127.0.0.1:9003/spring/ai/api/v1/tool-argument/schema
	 */
	@GetMapping("/schema")
	public ResponseEntity<JsonResult<?>> schema() {
		if (!bytedeskProperties.getDebug()) {
			return ResponseEntity.ok(JsonResult.error("Service is not available"));
		}
		try {
			return ResponseEntity.ok(JsonResult.success(toolArgumentTestService.schema()));
		}
		catch (Exception e) {
			log.error("tool-argument schema failed", e);
			return ResponseEntity.ok(JsonResult.error("Failed: " + e.getMessage()));
		}
	}

	// ============================================================
	// 3. 查看会话记忆（验证多轮对话生效）
	// ============================================================

	/**
	 * <p>查看指定 conversationId 已存储的记忆消息，验证多轮上下文是否被 SessionMemoryAdvisor 记住。</p>
	 *
	 * GET http://127.0.0.1:9003/spring/ai/api/v1/tool-argument/session?conversationId=tool-argument-demo
	 */
	@GetMapping("/session")
	public ResponseEntity<JsonResult<?>> session(
			@RequestParam(value = "conversationId", defaultValue = "tool-argument-demo") String conversationId) {
		if (!bytedeskProperties.getDebug()) {
			return ResponseEntity.ok(JsonResult.error("Service is not available"));
		}
		try {
			return ResponseEntity.ok(JsonResult.success(toolArgumentTestService.session(conversationId)));
		}
		catch (Exception e) {
			log.error("tool-argument session failed", e);
			return ResponseEntity.ok(JsonResult.error("Failed: " + e.getMessage()));
		}
	}

}
