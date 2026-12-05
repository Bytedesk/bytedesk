/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.chat;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiConfig;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingApi;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingModels.ZhipuaiEmbeddingRequest;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingModels.ZhipuaiEmbeddingResponse;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

/**
 * 智谱 对话调试服务（直连 HTTP，不依赖 z-ai-sdk）。
 *
 * <p>
 * 2026-12-02（规划 P0 SDK 替代）：底层由 {@code ZhipuAiClient.chat() / embeddings()} 换为
 * {@link ZhipuaiApi} / {@link ZhipuaiEmbeddingApi}。对外方法签名与返回语义保持不变，
 * 以下细节同时修正：
 * </p>
 * <ul>
 *   <li>Function Calling 的入参由 SDK {@code ChatFunction} 改为<b>原始 JSON Map</b>
 *       （与官方 {@code tools[].function} 同形），调用方无需再做类型转换</li>
 *   <li>异步结果状态判断：官方为 {@code PROCESSING / SUCCESS / FAIL}，
 *       旧代码判断 {@code "FAILED"} 会漏掉 {@code FAIL} 而一直轮询到超时，此处修正</li>
 * </ul>
 * <p>
 * 标注"暂不支持"的方法（图像 / 语音 / 文件 / 微调）仍返回占位，不在本服务范围
 * （语音 / 文件已有独立子包实现）。
 * </p>
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "spring.ai.zhipuai.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
public class ZhipuaiChatService {

    private static final String CLIENT_UNAVAILABLE_MESSAGE = "Zhipuai client is not available";

    private static final String DEFAULT_EMBEDDING_MODEL = "embedding-2";

    /** 官方异步任务状态 */
    private static final String TASK_SUCCESS = "SUCCESS";

    private static final String TASK_FAIL = "FAIL";

    /** 角色扮演使用的模型（原 z-ai-sdk Constants.ModelCharGLM3） */
    private static final String MODEL_CHAR_GLM3 = "charglm-3";

    private final ZhipuaiApi client;

    private final ZhipuaiEmbeddingApi embeddingApi;

    private final ZhipuaiConfig zhipuaiConfig;

    public ZhipuaiChatService(
            @Qualifier("zhipuaiApi") ObjectProvider<ZhipuaiApi> clientProvider,
            ZhipuaiConfig zhipuaiConfig,
            com.bytedesk.ai.provider.zhipuai.ZhipuaiHttpClientFactory httpClientFactory) {
        this.zhipuaiConfig = zhipuaiConfig;
        this.client = clientProvider.getIfAvailable();
        // 嵌入客户端：复用全局 api-key 单独构建（不依赖 embedding.enabled 开关，供调试接口 getEmbedding 使用）
        ZhipuaiEmbeddingApi embedding = null;
        if (zhipuaiConfig != null && zhipuaiConfig.getApiKey() != null && !zhipuaiConfig.getApiKey().isBlank()) {
            try {
                String baseUrl = com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils.normalizeBaseUrl(
                        zhipuaiConfig.getBaseUrl());
                embedding = ZhipuaiEmbeddingApi.builder()
                        .baseUrl(baseUrl)
                        .apiKey(zhipuaiConfig.getApiKey())
                        .restClientBuilder(httpClientFactory.builder(baseUrl))
                        .build();
            } catch (Exception e) {
                log.warn("Failed to build ZhipuaiEmbeddingApi for debug endpoints: {}", e.getMessage());
            }
        }
        this.embeddingApi = embedding;
    }

    private boolean isClientUnavailable(String operation) {
        if (client != null) {
            return false;
        }
        log.warn("Skipping Zhipuai {} because chat client is unavailable. Check spring.ai.zhipuai.api-key configuration", operation);
        return true;
    }

    // ────────────────────────────── 基础聊天 ──────────────────────────────

    /**
     * 同步聊天 - 非流式调用，一次性返回完整结果
     */
    public String chatSync(String message) {
        log.info("Zhipuai API sync request - message length: {}", message.length());
        long startTime = System.currentTimeMillis();
        if (isClientUnavailable("chatSync")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            ZhipuaiChatCompletionRequest request = baseRequest()
                    .messages(List.of(ZhipuaiChatMessage.user(message)))
                    .requestId(String.format("sync-%d", System.currentTimeMillis()))
                    .stream(false)
                    .build();
            log.info("Zhipuai API sync invoking model: {}", zhipuaiConfig.getModel());
            ZhipuaiChatCompletion response = client.chatCompletion(request);
            return extractResponseContent(response);
        } catch (Exception e) {
            log.error("Zhipuai API sync error: ", e);
            return "Error: " + e.getMessage();
        } finally {
            log.info("Zhipuai API sync completed in {}ms", System.currentTimeMillis() - startTime);
        }
    }

    /**
     * 流式聊天 - 返回 Flux<String>，每个元素为流式输出的一个 token
     */
    public Flux<String> chatStream(String message) {
        log.info("Zhipuai API stream request - message length: {}", message.length());
        if (isClientUnavailable("chatStream")) {
            return Flux.just(CLIENT_UNAVAILABLE_MESSAGE);
        }
        try {
            ZhipuaiChatCompletionRequest request = baseRequest()
                    .messages(List.of(ZhipuaiChatMessage.user(message)))
                    .requestId(String.format("stream-%d", System.currentTimeMillis()))
                    .stream(true)
                    .build();
            log.info("Zhipuai API stream invoking model: {}", zhipuaiConfig.getModel());
            return client.chatCompletionStreamFlux(request)
                    .doOnComplete(() -> log.info("Zhipuai API stream completed"))
                    .doOnError(error -> log.error("Zhipuai API stream error: ", error));
        } catch (Exception e) {
            log.error("Zhipuai API stream error: ", e);
            return Flux.just("Error: " + e.getMessage());
        }
    }

    /**
     * 角色扮演聊天
     */
    public String rolePlayChat(String message, String userInfo, String botInfo, String botName, String userName) {
        log.info("Zhipuai API role play request - message length: {}, botName: {}, userName: {}",
                message.length(), botName, userName);
        long startTime = System.currentTimeMillis();
        if (isClientUnavailable("rolePlayChat")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            Map<String, Object> meta = new HashMap<>();
            meta.put("user_info", userInfo);
            meta.put("bot_info", botInfo);
            meta.put("bot_name", botName);
            meta.put("user_name", userName);
            String requestId = String.format("roleplay-%d", System.currentTimeMillis());
            ZhipuaiChatCompletionRequest request = ZhipuaiChatCompletionRequest.builder()
                    .model(MODEL_CHAR_GLM3)
                    .stream(false)
                    .messages(List.of(ZhipuaiChatMessage.user(message)))
                    .meta(meta)
                    .requestId(requestId)
                    .build();
            log.info("Zhipuai API role play invoking model with requestId: {}", requestId);
            return extractResponseContent(client.chatCompletion(request));
        } catch (Exception e) {
            log.error("Zhipuai API role play error: ", e);
            return "Error: " + e.getMessage();
        } finally {
            log.info("Zhipuai API role play completed in {}ms", System.currentTimeMillis() - startTime);
        }
    }

    // ────────────────────────────── Function Calling ──────────────────────────────

    /**
     * Function Calling 聊天
     *
     * @param functions 原始 JSON（与官方 {@code tools[].function} 同形：name / description / parameters）
     */
    public String functionCallingChat(String message, List<Map<String, Object>> functions) {
        return functionCallingChat(message, null, null, functions);
    }

    /**
     * Function Calling 聊天（带自定义参数）
     */
    public String functionCallingChat(String message, String model, Double temperature,
            List<Map<String, Object>> functions) {
        log.info("Zhipuai API function calling request - message length: {}, model: {}, functions count: {}",
                message.length(), model, functions != null ? functions.size() : 0);
        long startTime = System.currentTimeMillis();
        if (isClientUnavailable("functionCallingChat")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            return extractResponseContent(client.chatCompletion(
                    buildFunctionCallingRequest(message, model, temperature, functions, false)));
        } catch (Exception e) {
            log.error("Zhipuai API function calling error: ", e);
            return "Error: " + e.getMessage();
        } finally {
            log.info("Zhipuai API function calling completed in {}ms", System.currentTimeMillis() - startTime);
        }
    }

    /**
     * 流式 Function Calling 聊天
     */
    public Flux<String> functionCallingChatStream(String message, List<Map<String, Object>> functions) {
        return functionCallingChatStream(message, null, null, functions);
    }

    /**
     * 流式 Function Calling 聊天（带自定义参数）
     */
    public Flux<String> functionCallingChatStream(String message, String model, Double temperature,
            List<Map<String, Object>> functions) {
        if (isClientUnavailable("functionCallingChatStream")) {
            return Flux.just(CLIENT_UNAVAILABLE_MESSAGE);
        }
        try {
            return client.chatCompletionStreamFlux(
                    buildFunctionCallingRequest(message, model, temperature, functions, true));
        } catch (Exception e) {
            log.error("Error in functionCallingChatStream", e);
            return Flux.just("Error: " + e.getMessage());
        }
    }

    private ZhipuaiChatCompletionRequest buildFunctionCallingRequest(String message, String model, Double temperature,
            List<Map<String, Object>> functions, boolean stream) {
        List<Map<String, Object>> tools = new ArrayList<>();
        if (functions != null) {
            for (Map<String, Object> function : functions) {
                Map<String, Object> tool = new HashMap<>();
                tool.put("type", "function");
                tool.put("function", function);
                tools.add(tool);
            }
        }
        return ZhipuaiChatCompletionRequest.builder()
                .model(model != null ? model : zhipuaiConfig.getModel())
                .stream(stream)
                .messages(List.of(ZhipuaiChatMessage.user(message)))
                .requestId(String.format(stream ? "function-stream-%d" : "function-%d", System.currentTimeMillis()))
                .temperature(temperature != null ? temperature : zhipuaiConfig.getTemperature())
                .topP(zhipuaiConfig.getTopP())
                .maxTokens(zhipuaiConfig.getMaxTokens())
                .tools(tools)
                .toolChoice("auto")
                .build();
    }

    // ────────────────────────────── 向量嵌入（调试用） ──────────────────────────────

    /**
     * 向量嵌入
     */
    public List<Double> getEmbedding(String text) {
        if (embeddingApi == null) {
            log.warn("Skipping Zhipuai getEmbedding because embedding client is unavailable");
            return new ArrayList<>();
        }
        if (text == null || text.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            ZhipuaiEmbeddingResponse response = embeddingApi.createEmbeddings(
                    new ZhipuaiEmbeddingRequest(resolveEmbeddingModel(), List.of(text), null));
            if (response == null || response.data() == null || response.data().isEmpty()) {
                return new ArrayList<>();
            }
            List<Double> embedding = response.data().get(0).embedding();
            return embedding != null ? embedding : new ArrayList<>();
        } catch (Exception e) {
            log.error("Zhipuai embedding error", e);
            return new ArrayList<>();
        }
    }

    /**
     * 批量向量嵌入
     */
    public List<List<Double>> getEmbeddings(List<String> texts) {
        if (embeddingApi == null) {
            log.warn("Skipping Zhipuai getEmbeddings because embedding client is unavailable");
            return new ArrayList<>();
        }
        if (texts == null || texts.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            ZhipuaiEmbeddingResponse response = embeddingApi.createEmbeddings(
                    new ZhipuaiEmbeddingRequest(resolveEmbeddingModel(), texts, null));
            if (response == null || response.data() == null || response.data().isEmpty()) {
                return new ArrayList<>();
            }
            return response.data().stream()
                    .map(item -> item.embedding() != null ? item.embedding() : List.<Double>of())
                    .toList();
        } catch (Exception e) {
            log.error("Zhipuai embeddings error", e);
            return new ArrayList<>();
        }
    }

    private String resolveEmbeddingModel() {
        String model = System.getProperty("spring.ai.zhipuai.embedding.options.model");
        return model == null || model.isBlank() ? DEFAULT_EMBEDDING_MODEL : model;
    }

    // ────────────────────────────── 异步 ──────────────────────────────

    /**
     * 异步聊天：创建任务并轮询结果
     */
    public String chatAsync(String message) {
        log.info("Zhipuai API async request - message length: {}", message.length());
        long startTime = System.currentTimeMillis();
        if (isClientUnavailable("chatAsync")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            ZhipuaiChatCompletionRequest request = ZhipuaiChatCompletionRequest.builder()
                    .model(zhipuaiConfig.getModel())
                    .stream(false)
                    .messages(List.of(ZhipuaiChatMessage.user(message)))
                    .build();
            log.info("Zhipuai API async invoking model");
            ZhipuaiChatCompletion response = client.createAsyncChatCompletion(request);
            if (response != null && response.id() != null) {
                String taskId = response.id();
                log.info("Zhipuai API async task created with taskId: {}", taskId);
                return pollAsyncResult(taskId);
            }
            return "Error: " + describeError(response);
        } catch (Exception e) {
            log.error("Zhipuai API async error: ", e);
            return "Error: " + e.getMessage();
        } finally {
            log.info("Zhipuai API async completed in {}ms", System.currentTimeMillis() - startTime);
        }
    }

    /**
     * 轮询异步结果。官方状态：{@code PROCESSING}（继续）、{@code SUCCESS}（完成）、{@code FAIL}（失败）。
     */
    private String pollAsyncResult(String taskId) {
        log.info("Zhipuai API starting async result polling for taskId: {}", taskId);
        if (isClientUnavailable("pollAsyncResult")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            int maxAttempts = 30;
            int attempt = 0;
            while (attempt < maxAttempts) {
                log.debug("Zhipuai API polling attempt {}/{} for taskId: {}", attempt + 1, maxAttempts, taskId);
                ZhipuaiChatCompletion result = client.retrieveAsyncResult(taskId);
                if (result != null) {
                    String status = result.taskStatus();
                    log.debug("Zhipuai API task status: {} for taskId: {}", status, taskId);
                    if (TASK_SUCCESS.equals(status)) {
                        log.info("Zhipuai API async task completed successfully for taskId: {}", taskId);
                        return extractResponseContent(result);
                    }
                    if (TASK_FAIL.equals(status)) {
                        log.error("Zhipuai API async task failed for taskId: {}", taskId);
                        return "Task failed";
                    }
                } else {
                    log.warn("Zhipuai API async polling response empty for taskId: {}", taskId);
                }
                attempt++;
                Thread.sleep(2000);
            }
            log.error("Zhipuai API async task timeout after {} attempts for taskId: {}", maxAttempts, taskId);
            return "Task timeout after " + maxAttempts + " attempts";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Error: interrupted";
        } catch (Exception e) {
            log.error("Zhipuai API error polling async result for taskId: {}", taskId, e);
            return "Error: " + e.getMessage();
        }
    }

    // ────────────────────────────── Web 搜索 ──────────────────────────────

    /**
     * 带Web搜索的聊天
     */
    public String chatWithWebSearch(String message, String searchQuery) {
        log.info("Zhipuai API web search request - message length: {}", message.length());
        long startTime = System.currentTimeMillis();
        if (isClientUnavailable("chatWithWebSearch")) {
            return CLIENT_UNAVAILABLE_MESSAGE;
        }
        try {
            Map<String, Object> webSearch = new HashMap<>();
            webSearch.put("search_query", searchQuery);
            webSearch.put("search_result", Boolean.TRUE);
            webSearch.put("enable", Boolean.TRUE);
            Map<String, Object> tool = new HashMap<>();
            tool.put("type", "web_search");
            tool.put("web_search", webSearch);
            String requestId = String.format("websearch-%d", System.currentTimeMillis());
            ZhipuaiChatCompletionRequest request = ZhipuaiChatCompletionRequest.builder()
                    .model(zhipuaiConfig.getModel())
                    .stream(false)
                    .messages(List.of(ZhipuaiChatMessage.user(message)))
                    .requestId(requestId)
                    .tools(List.of(tool))
                    .toolChoice("auto")
                    .build();
            log.info("Zhipuai API web search invoking model with requestId: {}", requestId);
            return extractResponseContent(client.chatCompletion(request));
        } catch (Exception e) {
            log.error("Zhipuai API web search error: ", e);
            return "Error: " + e.getMessage();
        } finally {
            log.info("Zhipuai API web search completed in {}ms", System.currentTimeMillis() - startTime);
        }
    }

    // ────────────────────────────── 响应解析 ──────────────────────────────

    private ZhipuaiChatCompletionRequest.Builder baseRequest() {
        return ZhipuaiChatCompletionRequest.builder()
                .model(zhipuaiConfig.getModel())
                .temperature(zhipuaiConfig.getTemperature())
                .topP(zhipuaiConfig.getTopP())
                .maxTokens(zhipuaiConfig.getMaxTokens());
    }

    private String extractResponseContent(ZhipuaiChatCompletion response) {
        if (response == null) {
            return "Error: Empty response";
        }
        if (response.isError()) {
            return "Error: " + response.error().describe();
        }
        if (response.choices() == null || response.choices().isEmpty() || response.choices().get(0).message() == null) {
            return "Error: Unknown error";
        }
        Object content = response.choices().get(0).message().content();
        return content != null ? ZhipuaiContentParser.extractTextFromContent(content) : null;
    }

    private String describeError(ZhipuaiChatCompletion response) {
        if (response == null) {
            return "Empty response";
        }
        return response.isError() ? response.error().describe() : "Unknown error";
    }

    // ────────────────────────────── 暂不支持（占位，与原实现一致） ──────────────────────────────

    /** 图像生成 - 暂不支持 */
    public String generateImage(String prompt) {
        return "Image generation is not supported in current SDK version";
    }

    /** 图像生成（带请求ID）- 暂不支持 */
    public String generateImage(String prompt, String requestId) {
        return "Image generation is not supported in current SDK version";
    }

    /** 语音合成 - 暂不支持（独立子包 tts/ 已实现） */
    public File generateSpeech(String text, String voice, String responseFormat) {
        log.warn("Speech synthesis is not supported in current SDK version");
        return null;
    }

    /** 自定义语音合成 - 暂不支持 */
    public File generateCustomSpeech(String text, String voiceText, File voiceData, String responseFormat) {
        log.warn("Custom voice synthesis is not supported in current SDK version");
        return null;
    }

    /** 文件上传 - 暂不支持（独立子包 file/ 已实现） */
    public String uploadFile(String filePath, String purpose) {
        return "File upload is not supported in current SDK version";
    }

    /** 查询文件列表 - 暂不支持 */
    public List<Map<String, Object>> queryFiles() {
        log.warn("File query is not supported in current SDK version");
        return new ArrayList<>();
    }

    /** 下载文件内容 - 暂不支持 */
    public File downloadFile(String fileId, String outputPath) {
        log.warn("File download is not supported in current SDK version");
        return null;
    }

    /** 创建微调任务 - 暂不支持 */
    public String createFineTuningJob(String model, String trainingFile) {
        return "Fine-tuning is not supported in current SDK version";
    }

    /** 查询微调任务 - 暂不支持 */
    public Map<String, Object> queryFineTuningJob(String jobId) {
        log.warn("Fine-tuning query is not supported in current SDK version");
        return new HashMap<>();
    }

    /** 语音模型聊天 - 暂不支持 */
    public String chatWithVoice(String message) {
        log.warn("Voice chat is not supported in current SDK version");
        return "Voice chat is not supported in current SDK version";
    }

    /** 测试流式响应功能（保留空实现，与原实现一致） */
    public void testStreamResponse() {
        if (isClientUnavailable("testStreamResponse")) {
            return;
        }
        log.info("Zhipuai API testing stream response...");
    }
}
