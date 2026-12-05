/**
 * 智谱 智能体 API（Agent API，基址 {@code /api/v1}）。
 *
 * <p>
 * 对应官方「内嵌智能体」（{@code general_translation} / {@code slides_glm_agent} 等），通过
 * {@code POST /v1/agents} 对话。与同级 {@code managedagent} 包（Managed Agents，独立产品线）
 * 是不同的接口，勿混淆。
 * </p>
 *
 * <p>
 * 全部直连 HTTP（{@code RestClient}），不使用 z-ai-sdk。
 * </p>
 */
package com.bytedesk.ai.provider.zhipuai.agent;
