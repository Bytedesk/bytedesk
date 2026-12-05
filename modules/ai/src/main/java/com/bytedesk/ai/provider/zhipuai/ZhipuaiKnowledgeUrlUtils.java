package com.bytedesk.ai.provider.zhipuai;

import java.net.URI;

import org.springframework.util.StringUtils;

public final class ZhipuaiKnowledgeUrlUtils {

    private ZhipuaiKnowledgeUrlUtils() {
    }

    public static String normalizeBaseUrl(String baseUrl) {
        String value = StringUtils.hasText(baseUrl) ? baseUrl.trim() : ZhipuaiUrlUtils.DEFAULT_ZHIPUAI_BASE_URL;
        URI uri = URI.create(value);
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Invalid Zhipuai base URL");
        }
        return uri.getScheme() + "://" + uri.getRawAuthority() + "/api/llm-application/open/";
    }
}
