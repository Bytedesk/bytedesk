package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.List;

public record ZhipuaiKnowledgeUploadOptions(Integer knowledgeType, List<String> customSeparator,
        Integer sentenceSize, Boolean parseImage, String callbackUrl, String callbackHeader,
        String wordNumLimit, String reqId) {
}
