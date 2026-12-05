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
package com.bytedesk.ai.provider.aliyun.openai.embedding;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * OpenAI 兼容文本向量（E2）：{@code POST /compatible-mode/v1/embeddings}。
 *
 * <p>响应原样透传（{@code data[].embedding} 可能为 float 数组或 base64 字符串）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiEmbeddingService {

    public static final String PATH = "/embeddings";

    private final AliyunRestClientSupport support;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public JsonNode embed(AliyunOpenaiEmbeddingRequest request) {
        validate(request);
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_OPENAI, request.getProviderUid(),
                AliyunOpenaiResponseUrlUtils::normalizeBaseUrl);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", request.getInput());
        if (request.getDimensions() != null) {
            body.put("dimensions", request.getDimensions());
        }
        if (StringUtils.hasText(request.getEncodingFormat())) {
            body.put("encoding_format", request.getEncodingFormat());
        }
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    });
            return objectMapper.readTree(raw);
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(AliyunOpenaiEmbeddingRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (request.getInput() == null || request.getInput().isEmpty()) {
            throw AliyunProviderException.invalid("input must not be empty");
        }
        if (request.getInput().size() > 25) {
            throw AliyunProviderException.invalid("input must contain at most 25 texts");
        }
        for (String text : request.getInput()) {
            if (!StringUtils.hasText(text)) {
                throw AliyunProviderException.invalid("input texts must not be blank");
            }
        }
        if (request.getDimensions() != null && request.getDimensions() <= 0) {
            throw AliyunProviderException.invalid("dimensions must be positive");
        }
        if (StringUtils.hasText(request.getEncodingFormat())
                && !"float".equals(request.getEncodingFormat()) && !"base64".equals(request.getEncodingFormat())) {
            throw AliyunProviderException.invalid("encodingFormat must be float or base64");
        }
    }
}
