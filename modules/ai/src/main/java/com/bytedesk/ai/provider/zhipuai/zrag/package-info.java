/**
 * 智谱 问答 Agent 流式对话（基址 {@code /api/zrag}）。
 *
 * <p>
 * 基于 ReAct 推理引擎，LLM 自主决定是否调用知识检索等工具，并通过 SSE 推送思考过程、
 * 工具调用和最终回答。与 {@code agent} 包（内嵌智能体，{@code /api/v1/agents}）是不同的接口。
 * </p>
 *
 * <p>
 * 全部直连 HTTP（{@code RestClient}），不使用 z-ai-sdk。
 * </p>
 */
package com.bytedesk.ai.provider.zhipuai.zrag;
