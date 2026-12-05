/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.embedding;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.volcengine.embedding.ArkMultimodalEmbeddingRequest.InputItem;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 多模态向量化 接口
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/embeddings")
@RequiredArgsConstructor
public class ArkEmbeddingRestController {

    private final ArkEmbeddingService embeddingService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 多模态向量化（完整参数）
     * POST http://127.0.0.1:9003/volcengine/embeddings/multimodal
     *
     * <pre>
     * {"model":"doubao-embedding-vision-251215","input":[{"type":"text","text":"天很蓝"}],"encoding_format":"float"}
     * </pre>
     */
    @Operation(summary = "Volcengine Multimodal Embedding",
            description = "Create a multimodal (text/image/video) embedding using the Volcengine Ark API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine multimodal embedding")
    @PostMapping("/multimodal")
    public ResponseEntity<JsonResult<ArkMultimodalEmbeddingResponse>> multimodal(
            @RequestBody ArkMultimodalEmbeddingRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine embedding service is not available", 500, null));
        }
        if (!embeddingService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(embeddingService.embed(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid volcengine embedding request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling volcengine multimodal embedding", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 文本向量化（便捷接口）
     * POST http://127.0.0.1:9003/volcengine/embeddings/text
     *
     * <pre>
     * {"texts":["天很蓝","海很宽"],"instructions":"Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:"}
     * </pre>
     *
     * <p>官方接口会将一次请求内的所有输入压缩为一个统一向量；若需逐条向量，
     * 本接口对每条文本分别请求，返回顺序与入参一致。</p>
     */
    @Operation(summary = "Volcengine Text Embedding",
            description = "Create dense embeddings for a list of texts using the Volcengine Ark API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine text embedding")
    @PostMapping("/text")
    public ResponseEntity<JsonResult<TextEmbeddingResponse>> text(@RequestBody TextEmbeddingRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine embedding service is not available", 500, null));
        }
        if (!embeddingService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            Assert.notEmpty(request.getTexts(), "texts must not be empty");
            List<List<Double>> embeddings = new ArrayList<>(request.getTexts().size());
            for (String text : request.getTexts()) {
                ArkMultimodalEmbeddingRequest single = new ArkMultimodalEmbeddingRequest();
                single.setModel(request.getModel());
                single.setInstructions(request.getInstructions());
                single.setDimensions(request.getDimensions());
                single.setInput(List.of(InputItem.ofText(text)));
                embeddings.add(embeddingService.embed(single).getData().getEmbedding());
            }
            TextEmbeddingResponse response = new TextEmbeddingResponse();
            response.setEmbeddings(embeddings);
            response.setDimensions(embeddings.isEmpty() ? 0 : embeddings.get(0).size());
            return ResponseEntity.ok(JsonResult.success(response));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid volcengine text embedding request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling volcengine text embedding", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 文本向量化 请求参数（便捷接口）
     */
    @lombok.Data
    public static class TextEmbeddingRequest {

        /** 模型编码，默认 doubao-embedding-vision-251215 */
        private String model;

        /** 待向量化的文本列表，逐条请求，返回顺序与入参一致 */
        private List<String> texts;

        /** 指令字段（推荐按业务场景定制） */
        private String instructions;

        /** 稠密向量输出维度，可选 */
        private Integer dimensions;
    }

    /**
     * 文本向量化 响应（便捷接口）
     */
    @lombok.Data
    public static class TextEmbeddingResponse {

        /** 与入参顺序一致的稠密向量列表 */
        private List<List<Double>> embeddings;

        /** 向量维度 */
        private Integer dimensions;
    }
}
