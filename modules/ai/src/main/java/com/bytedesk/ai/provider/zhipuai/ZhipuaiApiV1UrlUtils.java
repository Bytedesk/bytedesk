package com.bytedesk.ai.provider.zhipuai;

import java.net.URI;

/**
 * 智谱 Agent API（{@code /api/v1}）基址规范化工具。
 *
 * <p>
 * Agent API（{@code /v1/agents}）与对话补全的 {@code /api/paas/v4} 基址不同，因此不能复用
 * {@code ZhipuaiUrlUtils#normalizeBaseUrl}。与 response 包的 {@code ZhipuaiResponseUrlUtils} 一样，
 * 都从 {@code spring.ai.zhipuai.base-url} 取 scheme + host + port 推导，不新增配置项。
 * </p>
 */
public final class ZhipuaiApiV1UrlUtils {

    private ZhipuaiApiV1UrlUtils() {
    }

    public static String normalizeBaseUrl(String baseUrl) {
        URI uri = URI.create(ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl(baseUrl));
        return uri.getScheme() + "://" + uri.getRawAuthority() + "/api/v1/";
    }
}
