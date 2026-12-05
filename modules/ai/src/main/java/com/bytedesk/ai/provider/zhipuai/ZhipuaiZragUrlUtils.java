package com.bytedesk.ai.provider.zhipuai;

import java.net.URI;

public final class ZhipuaiZragUrlUtils {

    private ZhipuaiZragUrlUtils() {
    }

    public static String normalizeBaseUrl(String baseUrl) {
        URI knowledgeUrl = URI.create(ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl(baseUrl));
        return knowledgeUrl.getScheme() + "://" + knowledgeUrl.getRawAuthority() + "/api/zrag/";
    }
}
