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

import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟决策评估（System One API）调试接口：{@code /volcengine/decision/*}，仅在 {@code bytedesk.debug=true} 时可用。
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/decision")
@RequiredArgsConstructor
@Tag(name = "Volcengine Decision", description = "Volcengine Ark System One decision API (beta): noul / choice / score")
public class ArkDecisionController {

    private final ArkDecisionService decisionService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 决策评估：POST http://127.0.0.1:9003/volcengine/decision
     *
     * <pre>
     * {"model":"doubao-seed-2-1-lite-260915","state":"客户反馈：收到的杯子裂了，请退回货款。",
     *  "questions":{"refund":{"type":"noul","instructions":"客户是否明确要求退款？",
     *    "criteria":{"true":"客户明确提出退款","false":"客户未提出退款诉求"}}}}
     * </pre>
     */
    @Operation(summary = "Decision evaluation (System One, beta)",
            description = "Evaluate noul / choice / score questions against a shared state; multimodal state supported")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine decision")
    @PostMapping
    public ResponseEntity<JsonResult<ArkDecisionResult>> evaluate(@RequestBody ArkDecisionRequest request) {
        return handle("volcengine decision", () -> decisionService.evaluate(request));
    }

    /** 便捷：是非判断，返回概率。 */
    @Operation(summary = "Noul (yes/no probability)", description = "Single noul question; returns probability of criteria.true")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine decision noul")
    @PostMapping("/noul")
    public ResponseEntity<JsonResult<Double>> noul(@RequestBody SimpleRequest request) {
        return handle("volcengine decision noul", () -> decisionService.noul(
                request.getState(), request.getInstructions(), request.getTrueDesc(), request.getFalseDesc()));
    }

    /** 便捷：分类选择，返回命中选项。 */
    @Operation(summary = "Choice (classification)", description = "Single choice question; returns the selected option name")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine decision choice")
    @PostMapping("/choice")
    public ResponseEntity<JsonResult<String>> choice(@RequestBody ChoiceRequest request) {
        return handle("volcengine decision choice", () -> decisionService.choice(
                request.getState(), request.getInstructions(), request.getOptions()));
    }

    /** 便捷：评分判断，返回评分值。 */
    @Operation(summary = "Score (rating)", description = "Single score question; returns probability-weighted level index")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine decision score")
    @PostMapping("/score")
    public ResponseEntity<JsonResult<Double>> score(@RequestBody ScoreRequest request) {
        return handle("volcengine decision score", () -> decisionService.score(
                request.getState(), request.getInstructions(), request.getLevels()));
    }

    /** 是非判断请求 */
    @lombok.Data
    public static class SimpleRequest {
        private String state;
        private String instructions;
        @com.fasterxml.jackson.annotation.JsonProperty("true_desc")
        private String trueDesc;
        @com.fasterxml.jackson.annotation.JsonProperty("false_desc")
        private String falseDesc;
    }

    /** 分类选择请求 */
    @lombok.Data
    public static class ChoiceRequest {
        private String state;
        private String instructions;
        /** 选项名 → 说明 */
        private java.util.Map<String, Object> options;
    }

    /** 评分判断请求 */
    @lombok.Data
    public static class ScoreRequest {
        private String state;
        private String instructions;
        /** 档位说明，从低到高 */
        private java.util.List<String> levels;
    }

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine decision service is not available", 500, null));
        }
        if (!decisionService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (RestClientException e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
