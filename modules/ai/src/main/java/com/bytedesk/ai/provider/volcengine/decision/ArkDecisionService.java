/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.decision;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.volcengine.SpringAIVolcengineChatConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟决策评估（System One API，beta）服务
 *
 * <p>{@code POST /api/v1/systemone}，Beta 阶段必须携带请求头 {@code ark-beta-systemone-api: true}。
 * 官方 SDK（ark-runtime 0.20.0）尚未覆盖该接口，故基于 {@link RestClient} 直接调用。</p>
 *
 * <p>api-key 复用 {@code spring.ai.volcengine.api-key}；base-url 复用 {@code spring.ai.volcengine.base-url}
 * （经 {@link SpringAIVolcengineChatConfig#normalizeBaseUrl} 去掉 /api/v3 后拼接 /api/v1）。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/system-one-api</p>
 */
@Slf4j
@Service
public class ArkDecisionService {

    /** 接口路径（相对于域名根） */
    static final String SYSTEM_ONE_PATH = "/api/v1/systemone";

    /** Beta 阶段必传头 */
    static final String BETA_HEADER = "ark-beta-systemone-api";

    private static final Set<String> QUESTION_TYPES = Set.of(
            ArkDecisionRequest.TYPE_NOUL, ArkDecisionRequest.TYPE_CHOICE, ArkDecisionRequest.TYPE_SCORE);

    private static final int MAX_CHOICE_OPTIONS = 255;

    private static final int MAX_SCORE_LEVELS = 10;

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ArkDecisionService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
        this.objectMapper = new ObjectMapper();
        String root = StringUtils.hasText(baseUrl)
                ? SpringAIVolcengineChatConfig.normalizeBaseUrl(baseUrl)
                : "https://ark.cn-beijing.volces.com";
        // normalizeBaseUrl 已去掉结尾斜杠与 /api/v3，此处直接作为域名根
        this.restClient = restClientBuilder
                .baseUrl(root)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /** 是否已配置 API Key */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * 执行决策评估。
     *
     * @param request 请求（model / state / questions 必填）
     * @return 按问题 ID 组织的答案集合 + token 用量
     * @throws IllegalArgumentException 参数不满足约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      方舟接口调用失败
     */
    public ArkDecisionResult evaluate(ArkDecisionRequest request) {
        validate(request);
        Assert.state(isAvailable(), "Volcengine api key is not configured");

        String body;
        try {
            body = objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize volcengine decision request", e);
        }
        String raw = restClient.post()
                .uri(SYSTEM_ONE_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .header(BETA_HEADER, "true")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        try {
            ArkDecisionResult result = objectMapper.readValue(raw, ArkDecisionResult.class);
            log.debug("Volcengine decision evaluated: model={}, answers={}", result.getModel(),
                    result.getAnswers() != null ? result.getAnswers().keySet() : null);
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse volcengine decision response", e);
        }
    }

    /** 便捷：单问是非判断，返回「是」的概率。 */
    public double noul(String state, String instructions, String trueDesc, String falseDesc) {
        ArkDecisionRequest request = ArkDecisionRequest.builder()
                .model(ArkDecisionRequest.DEFAULT_MODEL)
                .state(state)
                .questions(Map.of("q", ArkDecisionRequest.Question.noul(instructions, trueDesc, falseDesc)))
                .build();
        Double value = evaluate(request).noulOf("q");
        Assert.notNull(value, "noul answer missing");
        return value;
    }

    /** 便捷：单问分类选择，返回命中选项名。 */
    public String choice(String state, String instructions, Map<String, Object> options) {
        ArkDecisionRequest request = ArkDecisionRequest.builder()
                .model(ArkDecisionRequest.DEFAULT_MODEL)
                .state(state)
                .questions(Map.of("q", ArkDecisionRequest.Question.choice(instructions, options)))
                .build();
        String value = evaluate(request).choiceOf("q");
        Assert.notNull(value, "choice answer missing");
        return value;
    }

    /** 便捷：单问评分判断，返回评分值。 */
    public double score(String state, String instructions, List<String> levels) {
        ArkDecisionRequest request = ArkDecisionRequest.builder()
                .model(ArkDecisionRequest.DEFAULT_MODEL)
                .state(state)
                .questions(Map.of("q", ArkDecisionRequest.Question.score(instructions, levels)))
                .build();
        Double value = evaluate(request).scoreOf("q");
        Assert.notNull(value, "score answer missing");
        return value;
    }

    // =====================================================================================
    // 校验
    // =====================================================================================

    static void validate(ArkDecisionRequest r) {
        Assert.notNull(r, "request must not be null");
        Assert.hasText(r.getModel(), "model must not be blank");
        Assert.notNull(r.getState(), "state is required");
        validateState(r.getState());
        Assert.notNull(r.getQuestions(), "questions is required");
        Assert.isTrue(!r.getQuestions().isEmpty(), "questions must contain at least 1 question");
        r.getQuestions().forEach((id, q) -> {
            Assert.hasText(id, "question id must not be blank");
            Assert.notNull(q, "questions[" + id + "] must not be null");
            Assert.hasText(q.getType(), "questions[" + id + "].type must not be blank");
            Assert.isTrue(QUESTION_TYPES.contains(q.getType()),
                    "questions[" + id + "].type must be one of " + QUESTION_TYPES + " but was " + q.getType());
            switch (q.getType()) {
                case ArkDecisionRequest.TYPE_NOUL -> {
                    if (q.getCriteria() != null) {
                        Assert.isInstanceOf(Map.class, q.getCriteria(),
                                "questions[" + id + "].criteria for noul must be an object {true, false}");
                    }
                }
                case ArkDecisionRequest.TYPE_CHOICE -> {
                    Assert.isInstanceOf(Map.class, q.getCriteria(),
                            "questions[" + id + "].criteria for choice must be an object {option: description}");
                    int size = ((Map<?, ?>) q.getCriteria()).size();
                    Assert.isTrue(size >= 1 && size <= MAX_CHOICE_OPTIONS,
                            "questions[" + id + "].criteria for choice must contain [1, " + MAX_CHOICE_OPTIONS
                                    + "] options but was " + size);
                }
                case ArkDecisionRequest.TYPE_SCORE -> {
                    Assert.isInstanceOf(List.class, q.getCriteria(),
                            "questions[" + id + "].criteria for score must be an array of level descriptions");
                    int size = ((List<?>) q.getCriteria()).size();
                    Assert.isTrue(size >= 1 && size <= MAX_SCORE_LEVELS,
                            "questions[" + id + "].criteria for score must contain [1, " + MAX_SCORE_LEVELS
                                    + "] levels but was " + size);
                }
                default -> throw new IllegalArgumentException("unsupported question type: " + q.getType());
            }
        });
    }

    /** state：string / string[] / object / object[]（数组不可混用字符串与对象，不可含 null） */
    static void validateState(Object state) {
        if (state instanceof String s) {
            Assert.isTrue(!s.isBlank(), "state string must not be blank");
            return;
        }
        if (state instanceof List<?> list) {
            Assert.isTrue(!list.isEmpty(), "state array must not be empty");
            boolean hasString = false;
            boolean hasObject = false;
            for (int i = 0; i < list.size(); i++) {
                Object e = list.get(i);
                Assert.notNull(e, "state[" + i + "] must not be null");
                if (e instanceof String) {
                    hasString = true;
                } else if (e instanceof Map<?, ?> || e instanceof ArkDecisionRequest.StatePart) {
                    hasObject = true;
                } else {
                    throw new IllegalArgumentException(
                            "state[" + i + "] must be a string or an object but was " + e.getClass().getSimpleName());
                }
            }
            Assert.isTrue(!(hasString && hasObject), "state array must not mix strings and objects");
            return;
        }
        if (state instanceof Map<?, ?>) {
            return;
        }
        throw new IllegalArgumentException(
                "state must be a string, string array, object or object array but was "
                        + state.getClass().getSimpleName());
    }
}
