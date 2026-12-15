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
package com.bytedesk.ai.springai.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.augment.AugmentedToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.bytedesk.ai.springai.adviser.MyLoggingAdvisor;
import com.bytedesk.ai.springai.tool.WeatherService;
import com.bytedesk.ai.springai.tool.WeatherTools;

import lombok.extern.slf4j.Slf4j;

/**
 * 工具参数增强（Tool Argument Augmenter）测试服务
 * <p>
 * 复刻 spring-ai-examples 中 tool-argument-augmenter-demo 的完整链路：
 * {@link AugmentedToolCallbackProvider} 透明地把 {@link AgentThinking} 注入工具 schema，
 * LLM 调用工具时同步输出推理过程、置信度与记忆笔记，消费后剥离再调用原始工具；
 * 配合 {@link SessionAdvisors} 会话记忆与 {@code entity(...)} 结构化输出，
 * 一次调用即可同时拿到「工具结果 + LLM 思考记录」。
 * </p>
 *
 * @see com.bytedesk.ai.springai.controller.ToolArgumentTestController
 */
@Slf4j
@Service
public class ToolArgumentTestService {

	/**
	 * 使用 Spring AI 原生 deepseekChatModel：内置 function calling，
	 * 支持把 defaultTools(...) 注册的工具传给 LLM。
	 */
	private final ChatModel chatModel;

	/**
	 * 真实天气数据来源，供 {@link WeatherTools} 使用。
	 */
	private final WeatherService weatherService;

	/**
	 * 共享的会话记忆服务（单例，进程内存储）。
	 * <p>
	 * 必须全请求共享同一实例，同一 {@code conversationId} 的多轮消息才能被记住；
	 * 若每次请求新建，则第二次请求读不到第一次的历史。
	 * </p>
	 */
	private final SessionService sessionService = DefaultSessionService
		.builder()
		.sessionRepository(InMemorySessionRepository.builder().build())
		.build();

	public ToolArgumentTestService(
			@Qualifier("deepseekChatModel") ObjectProvider<ChatModel> deepseekChatModelProvider,
			WeatherService weatherService) {
		this.chatModel = deepseekChatModelProvider.getIfAvailable();
		this.weatherService = weatherService;
	}

	/**
	 * 透明注入到工具调用 schema 中的 Agent 思考记录。
	 * <p>
	 * 这些字段不属于工具本身，由增强逻辑追加到入参 schema，
	 * LLM 调用工具时必须一并填写，消费后从实际入参中移除。
	 * </p>
	 */
	public record AgentThinking(
			@ToolParam(description = "Your step-by-step reasoning for why you're calling this tool and what you expect",
					required = true) String innerThought,

			@ToolParam(description = "Confidence level (low, medium, high) in this tool choice",
					required = false) String confidence,

			@ToolParam(description = "Key insights to remember for future interactions",
					required = true) List<String> memoryNotes) {
	}

	/**
	 * 结构化输出：一次调用同时返回工具结果与 LLM 思考记录。
	 */
	public record AgentResponse(String result, AgentThinking thinking) {
	}

	/**
	 * 单次工具调用捕获到的增强事件。
	 */
	public record AugmentEvent(String tool, String rawInput, AgentThinking thinking) {
	}

	/**
	 * 演示 DemoApplication 的完整用法：工具参数增强 + 会话记忆 + 结构化输出。
	 *
	 * @param message 用户输入
	 * @param conversationId 会话 ID，同一 ID 内多轮共享记忆
	 * @return 结果 map（含 advisor / message / conversationId / result / thinking / augmentEvents / explain）
	 */
	public Map<String, Object> augment(String message, String conversationId) {
		log.info("[tool-argument] request: conversationId={}, message={}", conversationId, message);

		// 每次请求独立收集增强事件，天然按请求隔离，无需 ThreadLocal
		List<AugmentEvent> events = Collections.synchronizedList(new ArrayList<>());

		ChatClient chatClient = ChatClient.builder(chatModel)
			.defaultTools(buildProvider(events))
			// 会话记忆 Advisor（order = HIGHEST_PRECEDENCE + 1000），保留最近 100 条事件
			.defaultAdvisors(SessionAdvisors.builder(sessionService)
				.memory(memory -> memory.eventFilter(EventFilter.lastN(100)))
				.build())
			.defaultAdvisors(MyLoggingAdvisor.builder().order(0).showAvailableTools(true).build())
			.build();

		AgentResponse answer = chatClient.prompt()
			.user(message)
			.advisors(SessionAdvisors.session(conversationId))
			.call()
			.entity(AgentResponse.class);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("advisor", "AugmentedToolCallbackProvider<AgentThinking>");
		result.put("message", message);
		result.put("conversationId", conversationId);
		if (answer != null) {
			result.put("result", answer.result());
			result.put("thinking", answer.thinking());
		}
		result.put("augmentEvents", List.copyOf(events));
		result.put("explain", "工具参数增强：透明地向工具 schema 注入 AgentThinking（innerThought/confidence/memoryNotes），"
				+ "LLM 在调用工具时同步输出推理过程，消费后剥离再调用实际工具；"
				+ "同一 conversationId 的多轮对话由 SessionMemoryAdvisor 记忆。查看服务端 TOOL-AUGMENT-DEMO 日志。");
		return result;
	}

	/**
	 * 不调用 LLM，仅导出增强后的工具定义，便于直接核对注入的参数 schema。
	 *
	 * @return 结果 map（含 argumentType / tools / explain）
	 */
	public Map<String, Object> schema() {
		List<ToolCallback> callbacks = List.of(buildProvider(new ArrayList<>()).getToolCallbacks());

		List<Map<String, Object>> tools = new ArrayList<>();
		for (ToolCallback callback : callbacks) {
			ToolDefinition definition = callback.getToolDefinition();
			Map<String, Object> tool = new LinkedHashMap<>();
			tool.put("name", definition.name());
			tool.put("description", definition.description());
			tool.put("inputSchema", definition.inputSchema());
			tools.add(tool);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("argumentType", AgentThinking.class.getSimpleName());
		result.put("tools", tools);
		result.put("explain", "对比 inputSchema 中额外的 innerThought / confidence / memoryNotes 字段，"
				+ "即可确认增强参数已注入原始工具 schema。");
		return result;
	}

	/**
	 * 查看指定会话已存储的记忆消息，用于验证多轮对话是否生效。
	 *
	 * @param conversationId 会话 ID
	 * @return 结果 map（含 conversationId / messageCount / messages）
	 */
	public Map<String, Object> session(String conversationId) {
		List<Message> messages = sessionService.getMessages(conversationId);

		List<Map<String, Object>> items = new ArrayList<>();
		for (Message message : messages) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("type", message.getMessageType().name());
			item.put("text", message.getText());
			items.add(item);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("conversationId", conversationId);
		result.put("messageCount", messages.size());
		result.put("messages", items);
		return result;
	}

	private AugmentedToolCallbackProvider<AgentThinking> buildProvider(List<AugmentEvent> events) {
		return AugmentedToolCallbackProvider.<AgentThinking>builder()
			.toolObject(new WeatherTools(weatherService))
			.argumentType(AgentThinking.class)
			.argumentConsumer(event -> {
				AgentThinking thinking = event.arguments();
				events.add(new AugmentEvent(event.toolDefinition().name(), event.rawInput(), thinking));

				log.info("LLM Reasoning: {}", thinking.innerThought());
				log.info("Confidence: {}", thinking.confidence());
				log.info("Memory Notes: {}", thinking.memoryNotes());
				log.info("Tool: {}", event.toolDefinition().name());
			})
			// 消费后剥离增强参数，避免把 innerThought 等传给实际工具方法
			.removeExtraArgumentsAfterProcessing(true)
			.build();
	}

}
