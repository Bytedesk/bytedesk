/**
 * 阿里云百炼 OpenAI 兼容协议（{@code /compatible-mode/v1}）的 provider 层实现，按功能拆分为子包：
 *
 * <ul>
 * <li>{@code common} — 跨功能共享的 baseUrl 规范化、provider 连接解析与异常类型；</li>
 * <li>{@code embedding} / {@code rerank} — 向量与重排；</li>
 * <li>{@code translation} — 文本翻译（Qwen-MT）与音视频翻译（LiveTranslate）；</li>
 * <li>{@code file} — 文件上传 / 列表 / 读取 / 删除；</li>
 * <li>{@code intent} — 意图理解（tongyi-intent-detect-v3）；</li>
 * <li>{@code response} — Responses API（含历史 {@code /aliyun/openai/response} 路径）；</li>
 * <li>{@code springai} — Spring AI 集成（ChatClient 配置、对话服务、机器人迁移）。</li>
 * </ul>
 *
 * <p>扩展接口默认关闭（{@code spring.ai.aliyun.rest.enabled=false}），要求 {@code LLM_PROVIDER_READ} 权限。
 * 顶层包本身不再包含具体实现类。</p>
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.openai;

import org.jspecify.annotations.NullMarked;
