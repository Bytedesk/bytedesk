/**
 * 阿里云百炼 Provider 扩展接口（向量 / 重排 / 翻译 / 文件 / 模型管理 / 账单）。
 *
 * <p>按协议分包：{@code dashscope} 为 DashScope 原生协议，{@code openai} 为 OpenAI 兼容协议，
 * {@code billing} 为阿里云 OpenAPI（占位）。共享基础设施：</p>
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport} —— provider 解析（失败关闭 + 租户校验）、
 *     凭据回退矩阵、RestClient 构造（禁用 HttpClient 自动重试）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.AliyunProviderException} —— 统一错误模型（本地 / 上游，含 request_id）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.AliyunSseSupport} —— 协议感知的 SSE 转发（原生 EOF / 兼容 [DONE]）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.AliyunAdminAccess} —— 共享上游账号下按 ID 操作资源的管理员门禁；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.AliyunControllerSupport} —— Controller 共用的开关与错误映射。</li>
 * </ul>
 *
 * <p>所有扩展接口默认关闭（{@code spring.ai.aliyun.rest.enabled=false}），位于受认证保护的
 * {@code /api/v1/aliyun/**}，要求 {@code LLM_PROVIDER_READ} 权限；未指定 {@code providerUid} 时只有在
 * {@code spring.ai.aliyun.rest.allow-global=true} 时才允许使用全局配置。</p>
 *
 * <p>规划文档：{@code docs/plans/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md}</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun;

import org.jspecify.annotations.NullMarked;
