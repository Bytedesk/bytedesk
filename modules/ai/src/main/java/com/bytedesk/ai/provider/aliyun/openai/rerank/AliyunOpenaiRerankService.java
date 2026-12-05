/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.rerank;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankService;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiRerankUrlUtils;

/**
 * OpenAI 兼容文本重排（E6）：{@code POST /compatible-api/v1/reranks}，响应顶层 {@code results[]}。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiRerankService {

    public static final String PATH = "/reranks";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeRerankResponse rerank(AliyunOpenaiRerankRequest request) {
        validate(request);
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_OPENAI, request.getProviderUid(),
                AliyunOpenaiRerankUrlUtils::normalizeBaseUrl);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("query", request.getQuery());
        body.put("documents", request.getDocuments());
        if (request.getTopN() != null) {
            body.put("top_n", request.getTopN());
        }
        if (request.getReturnDocuments() != null) {
            body.put("return_documents", request.getReturnDocuments());
        }
        if (StringUtils.hasText(request.getInstruct())) {
            body.put("instruct", request.getInstruct());
        }
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return DashscopeRerankService.toResponse(MAPPER.readTree(raw), false);
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(AliyunOpenaiRerankRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getQuery())) {
            throw AliyunProviderException.invalid("query must not be blank");
        }
        if (request.getDocuments() == null || request.getDocuments().isEmpty()) {
            throw AliyunProviderException.invalid("documents must not be empty");
        }
        if (request.getDocuments().size() > 500) {
            throw AliyunProviderException.invalid("documents must contain at most 500 items");
        }
        if (request.getTopN() != null && (request.getTopN() < 1 || request.getTopN() > request.getDocuments().size())) {
            throw AliyunProviderException.invalid("topN must be within [1, documents.size]");
        }
    }
}
