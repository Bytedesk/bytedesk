/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-02-13 13:41:56
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-02 13:50:00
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
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatMessage.ZhipuaiContentPart;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

/**
 * 智谱 调试接口（仅 {@code bytedesk.debug=true} 时可用）。
 *
 * <p>
 * 2026-12-02（规划 P0 SDK 替代）：移除对 z-ai-sdk 的直接依赖——
 * 原先本类直接持有 {@code ZhipuAiClient} 并自行拼装 {@code ChatCompletionCreateParams}，
 * 现统一改为通过 {@link ZhipuaiChatService} / {@link ZhipuaiApi}（RestClient）调用；
 * Function Calling 的入参改为原始 JSON Map，与官方 {@code tools[].function} 同形，无需再做类型转换。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "spring.ai.zhipuai.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
@ConditionalOnBean(ZhipuaiApi.class)
public class ZhipuaiChatController {

    private final ZhipuaiApi zhipuaiApi;

    private final BytedeskProperties bytedeskProperties;

    private final ZhipuaiChatService zhipuaiChatService;

    @Qualifier("virtualAsyncExecutor")
    private final ExecutorService executorService;

    private static final String VLM_MODEL = "glm-4.5v";

    /**
     * 同步调用
     * GET http://127.0.0.1:9003/zhipuai/sync?message=hello
     */
    @GetMapping("/sync")
    public ResponseEntity<JsonResult<?>> chatSync(@RequestParam("message") String message) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String result = zhipuaiChatService.chatSync(message);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in chat sync", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 流式调用
     * GET http://127.0.0.1:9003/zhipuai/stream?message=hello
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestParam("message") String message) {
        if (!bytedeskProperties.getDebug()) {
            return Flux.empty();
        }

        return zhipuaiChatService.chatStream(message)
                .map(chunk -> "data: " + chunk + "\n\n");
    }

    /**
     * SSE调用 - 使用流式接口，逐token推送
     * GET http://127.0.0.1:9003/zhipuai/sse?message=hello
     */
    @GetMapping(value = "/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatSse(@RequestParam("message") String message) {
        if (!bytedeskProperties.getDebug()) {
            return null;
        }

        SseEmitter emitter = new SseEmitter(180_000L); // 3分钟超时

        zhipuaiChatService.chatStream(message)
                .doOnNext(chunk -> {
                    try {
                        emitter.send(SseEmitter.event().data(chunk));
                    } catch (Exception e) {
                        log.error("SSE send error", e);
                    }
                })
                .doOnComplete(() -> {
                    log.info("SSE stream completed");
                    emitter.complete();
                })
                .doOnError(error -> {
                    log.error("SSE stream error", error);
                    emitter.completeWithError(error);
                })
                .subscribe();

        emitter.onTimeout(() -> {
            log.warn("SSE connection timed out");
            emitter.complete();
        });

        emitter.onCompletion(() -> {
            log.info("SSE connection completed");
        });

        return emitter;
    }

    /**
     * 角色扮演
     * GET
     * http://127.0.0.1:9003/zhipuai/roleplay?message=hello&userInfo=...&botInfo=...&botName=...&userName=...
     */
    @GetMapping("/roleplay")
    public ResponseEntity<JsonResult<?>> rolePlayChat(
            @RequestParam("message") String message,
            @RequestParam("userInfo") String userInfo,
            @RequestParam("botInfo") String botInfo,
            @RequestParam("botName") String botName,
            @RequestParam("userName") String userName) {

        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String result = zhipuaiChatService.rolePlayChat(message, userInfo, botInfo, botName, userName);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in role play chat", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * Function Calling 同步调用
     * POST http://127.0.0.1:9003/zhipuai/function-call
     *
     * <pre>
     * {"message":"...","functions":[{"name":"get_weather","description":"...","parameters":{"type":"object","properties":{...}}}]}
     * </pre>
     */
    @PostMapping("/function-call")
    public ResponseEntity<JsonResult<?>> functionCallingChat(@RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String message = (String) request.get("message");
            List<Map<String, Object>> functions = extractFunctions(request);
            String result = zhipuaiChatService.functionCallingChat(message, functions);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in function calling chat", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * Function Calling 流式调用
     * POST http://127.0.0.1:9003/zhipuai/function-call/stream
     */
    @PostMapping(value = "/function-call/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> functionCallingChatStream(@RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return Flux.empty();
        }
        try {
            String message = (String) request.get("message");
            List<Map<String, Object>> functions = extractFunctions(request);
            return zhipuaiChatService.functionCallingChatStream(message, functions)
                    .map(chunk -> "data: " + chunk + "\n\n");
        } catch (Exception e) {
            log.error("Error in function calling stream", e);
            return Flux.just("data: Error: " + e.getMessage() + "\n\n");
        }
    }

    /**
     * 从请求体提取 functions（原始 JSON，与官方 tools[].function 同形，直接透传）。
     */
    private static List<Map<String, Object>> extractFunctions(Map<String, Object> request) {
        Object raw = request.get("functions");
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> map)) {
                    throw new IllegalArgumentException("Each function must be an object");
                }
                Map<String, Object> function = new HashMap<>();
                map.forEach((key, value) -> {
                    if (!(key instanceof String name)) {
                        throw new IllegalArgumentException("Function keys must be strings");
                    }
                    function.put(name, value);
                });
                result.add(function);
            }
            return result;
        }
        throw new IllegalArgumentException("functions must be an array");
    }

    /** 构造一个 function 工具的原始 JSON（与官方 tools[].function 同形）。 */
    private static Map<String, Object> function(String name, String description, Map<String, Object> parameters) {
        Map<String, Object> function = new HashMap<>();
        function.put("name", name);
        function.put("description", description);
        function.put("parameters", parameters);
        return function;
    }

    /** 构造 JSON Schema：{"type":"object","properties":{"name":{"type":"string","description":"..."}}} */
    private static Map<String, Object> objectSchema(Map<String, Map<String, Object>> properties) {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        return schema;
    }

    private static Map<String, Object> stringProperty(String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "string");
        property.put("description", description);
        return property;
    }

    /**
     * 示例：查询天气的 Function Calling
     * GET http://127.0.0.1:9003/zhipuai/weather?city=北京
     */
    @GetMapping("/weather")
    public ResponseEntity<JsonResult<?>> weatherFunctionCall(@RequestParam("city") String city) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            Map<String, Map<String, Object>> properties = new HashMap<>();
            properties.put("city", stringProperty("城市名称"));
            List<Map<String, Object>> functions = List.of(
                    function("get_weather", "获取指定城市的天气信息", objectSchema(properties)));

            String message = "请告诉我" + city + "的天气情况";
            String result = zhipuaiChatService.functionCallingChat(message, functions);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in weather function call", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 示例：查询航班信息的 Function Calling
     * GET http://127.0.0.1:9003/zhipuai/flight?from=成都&to=北京
     */
    @GetMapping("/flight")
    public ResponseEntity<JsonResult<?>> flightFunctionCall(
            @RequestParam("from") String from,
            @RequestParam("to") String to) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            Map<String, Map<String, Object>> properties = new HashMap<>();
            properties.put("departure", stringProperty("出发城市"));
            properties.put("destination", stringProperty("目的地城市"));
            List<Map<String, Object>> functions = List.of(
                    function("query_flight_prices", "查询航班价格信息", objectSchema(properties)));

            String message = "请查询从" + from + "到" + to + "的航班价格";
            String result = zhipuaiChatService.functionCallingChat(message, functions);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in flight function call", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 图像生成
     * POST http://127.0.0.1:9003/zhipuai/image
     */
    @PostMapping("/image")
    public ResponseEntity<JsonResult<?>> generateImage(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String prompt = request.get("prompt");
            String requestId = request.get("requestId");

            if (prompt == null || prompt.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Prompt is required"));
            }

            String result = zhipuaiChatService.generateImage(prompt, requestId);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in image generation", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 向量嵌入
     * POST http://127.0.0.1:9003/zhipuai/embedding
     */
    @PostMapping("/embedding")
    public ResponseEntity<JsonResult<?>> getEmbedding(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String text = request.get("text");

            if (text == null || text.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Text is required"));
            }

            List<Double> result = zhipuaiChatService.getEmbedding(text);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in embedding", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 批量向量嵌入
     * POST http://127.0.0.1:9003/zhipuai/embeddings
     */
    @PostMapping("/embeddings")
    public ResponseEntity<JsonResult<?>> getEmbeddings(@RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            @SuppressWarnings("unchecked")
            List<String> texts = (List<String>) request.get("texts");

            if (texts == null || texts.isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Texts are required"));
            }

            List<List<Double>> result = zhipuaiChatService.getEmbeddings(texts);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in embeddings", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 语音合成
     * POST http://127.0.0.1:9003/zhipuai/speech
     */
    @PostMapping("/speech")
    public ResponseEntity<JsonResult<?>> generateSpeech(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String text = request.get("text");
            String voice = request.get("voice");
            String responseFormat = request.get("responseFormat");

            if (text == null || text.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Text is required"));
            }

            File result = zhipuaiChatService.generateSpeech(text, voice, responseFormat);
            if (result != null) {
                return ResponseEntity.ok(JsonResult.success("Speech generated: " + result.getAbsolutePath()));
            } else {
                return ResponseEntity.ok(JsonResult.error("Failed to generate voice"));
            }
        } catch (Exception e) {
            log.error("Error in voice generation", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 自定义语音合成
     * POST http://127.0.0.1:9003/zhipuai/voice/custom
     */
    @PostMapping("/voice/custom")
    public ResponseEntity<JsonResult<?>> generateCustomSpeech(@RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String text = (String) request.get("text");
            String voiceText = (String) request.get("voiceText");
            String voiceDataPath = (String) request.get("voiceDataPath");
            String responseFormat = (String) request.get("responseFormat");

            if (text == null || text.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Text is required"));
            }

            if (voiceDataPath == null || voiceDataPath.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Voice data path is required"));
            }

            File voiceData = new File(voiceDataPath);
            if (!voiceData.exists()) {
                return ResponseEntity.ok(JsonResult.error("Voice data file not found"));
            }

            File result = zhipuaiChatService.generateCustomSpeech(text, voiceText, voiceData, responseFormat);
            if (result != null) {
                return ResponseEntity.ok(JsonResult.success("Custom voice generated: " + result.getAbsolutePath()));
            } else {
                return ResponseEntity.ok(JsonResult.error("Failed to generate custom voice"));
            }
        } catch (Exception e) {
            log.error("Error in custom voice generation", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 文件上传
     * POST http://127.0.0.1:9003/zhipuai/file/upload
     */
    @PostMapping("/file/upload")
    public ResponseEntity<JsonResult<?>> uploadFile(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String filePath = request.get("filePath");
            String purpose = request.get("purpose");

            if (filePath == null || filePath.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("File path is required"));
            }

            if (purpose == null || purpose.trim().isEmpty()) {
                purpose = "fine-tune";
            }

            String result = zhipuaiChatService.uploadFile(filePath, purpose);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in file upload", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 查询文件列表
     * GET http://127.0.0.1:9003/zhipuai/files
     */
    @GetMapping("/files")
    public ResponseEntity<JsonResult<?>> queryFiles() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            List<Map<String, Object>> result = zhipuaiChatService.queryFiles();
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in query files", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 下载文件
     * POST http://127.0.0.1:9003/zhipuai/file/download
     */
    @PostMapping("/file/download")
    public ResponseEntity<JsonResult<?>> downloadFile(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String fileId = request.get("fileId");
            String outputPath = request.get("outputPath");

            if (fileId == null || fileId.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("File ID is required"));
            }

            if (outputPath == null || outputPath.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Output path is required"));
            }

            File result = zhipuaiChatService.downloadFile(fileId, outputPath);
            if (result != null) {
                return ResponseEntity.ok(JsonResult.success("File downloaded: " + result.getAbsolutePath()));
            } else {
                return ResponseEntity.ok(JsonResult.error("Failed to download file"));
            }
        } catch (Exception e) {
            log.error("Error in file download", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 创建微调任务
     * POST http://127.0.0.1:9003/zhipuai/finetune/create
     */
    @PostMapping("/finetune/create")
    public ResponseEntity<JsonResult<?>> createFineTuningJob(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String model = request.get("model");
            String trainingFile = request.get("trainingFile");

            if (model == null || model.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Model is required"));
            }

            if (trainingFile == null || trainingFile.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Training file is required"));
            }

            String result = zhipuaiChatService.createFineTuningJob(model, trainingFile);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in create fine-tuning job", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 查询微调任务
     * GET http://127.0.0.1:9003/zhipuai/finetune/{jobId}
     */
    @GetMapping("/finetune/{jobId}")
    public ResponseEntity<JsonResult<?>> queryFineTuningJob(@PathVariable String jobId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            Map<String, Object> result = zhipuaiChatService.queryFineTuningJob(jobId);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in query fine-tuning job", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 异步聊天
     * POST http://127.0.0.1:9003/zhipuai/async
     */
    @PostMapping("/async")
    public ResponseEntity<JsonResult<?>> chatAsync(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String message = request.get("message");

            if (message == null || message.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Message is required"));
            }

            String result = zhipuaiChatService.chatAsync(message);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in async chat", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 带Web搜索的聊天
     * POST http://127.0.0.1:9003/zhipuai/websearch
     */
    @PostMapping("/websearch")
    public ResponseEntity<JsonResult<?>> chatWithWebSearch(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String message = request.get("message");
            String searchQuery = request.get("searchQuery");

            if (message == null || message.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Message is required"));
            }

            if (searchQuery == null || searchQuery.trim().isEmpty()) {
                searchQuery = message; // 如果没有指定搜索查询，使用消息作为搜索查询
            }

            String result = zhipuaiChatService.chatWithWebSearch(message, searchQuery);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in web search chat", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * 语音模型聊天
     * POST http://127.0.0.1:9003/zhipuai/voice
     */
    @PostMapping("/voice")
    public ResponseEntity<JsonResult<?>> chatWithVoice(@RequestBody Map<String, String> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }

        try {
            String message = request.get("message");

            if (message == null || message.trim().isEmpty()) {
                return ResponseEntity.ok(JsonResult.error("Message is required"));
            }

            String result = zhipuaiChatService.chatWithVoice(message);
            return ResponseEntity.ok(JsonResult.success(result));
        } catch (Exception e) {
            log.error("Error in voice chat", e);
            return ResponseEntity.ok(JsonResult.error("Error: " + e.getMessage()));
        }
    }

    /**
     * https://docs.bigmodel.cn/cn/guide/models/vlm/glm-4.5v#java
     *
     * 测试智谱AI: GLM-4.5v模型，带图片输入，描述图片内容。同步接口
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v
     */
    @GetMapping("/test/glm4.5v")
    public ResponseEntity<JsonResult<?>> testZhipuai() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }
        try {
            ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                    ZhipuaiContentPart.text("描述下这张图片"),
                    ZhipuaiContentPart.imageUrl(
                            "https://aigc-files.bigmodel.cn/api/cogview/20250723213827da171a419b9b4906_0.png")));
            ZhipuaiChatCompletion response = zhipuaiApi.chatCompletion(request);
            return toVlmResult(response, "Zhipuai test reply");
        } catch (Exception e) {
            log.error("Error in testZhipuai", e);
            return ResponseEntity.ok(JsonResult.error("Zhipuai test failed: " + e.getMessage()));
        }
    }

    /**
     * https://docs.bigmodel.cn/cn/guide/models/vlm/glm-4.5v#java
     *
     * 测试智谱AI: GLM-4.5v模型，带图片输入，描述图片内容。异步接口
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v/async
     */
    @GetMapping(value = "/test/glm4.5v/async", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter testZhipuaiAsync() {
        SseEmitter emitter = new SseEmitter(180_000L); // 3分钟超时
        if (!bytedeskProperties.getDebug()) {
            emitter.complete();
            return emitter;
        }

        executorService.execute(() -> {
            try {
                ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                        ZhipuaiContentPart.text("从右边数第二瓶啤酒的坐标?  以 [[xmin,ymin,xmax,ymax]] format 格式返回"),
                        ZhipuaiContentPart.imageUrl(
                                "https://cloudcovert-1305175928.cos.ap-guangzhou.myqcloud.com/%E5%9B%BE%E7%89%87grounding.PNG")))
                        .toBuilder().stream(true).build();
                zhipuaiApi.chatCompletionStream(request,
                        chunk -> {
                            try {
                                if (chunk.choices() != null && !chunk.choices().isEmpty()) {
                                    String delta = chunk.firstText();
                                    log.info("SSE send: {}", delta);
                                    emitter.send(SseEmitter.event().data(delta));
                                }
                            } catch (Exception e) {
                                log.error("SSE send error", e);
                                emitter.completeWithError(e);
                            }
                        },
                        error -> {
                            log.error("SSE stream error", error);
                            emitter.completeWithError(error);
                        },
                        emitter::complete);
            } catch (Exception e) {
                log.error("Error in testZhipuaiAsync SSE", e);
                try {
                    emitter.send(SseEmitter.event().data("Error: " + e.getMessage()));
                } catch (Exception ignored) {
                }
                emitter.completeWithError(e);
            }
        });

        emitter.onTimeout(() -> {
            log.warn("testZhipuaiAsync SSE connection timed out");
            emitter.complete();
        });

        emitter.onCompletion(() -> {
            log.info("testZhipuaiAsync SSE connection completed");
        });

        emitter.onError((e) -> {
            log.warn("testZhipuaiAsync SSE connection error: {}", e.getMessage());
            emitter.complete();
        });

        return emitter;
    }

    /**
     * https://docs.bigmodel.cn/cn/guide/models/vlm/glm-4.5v#java-2
     * 图片理解，多张图片。不支持同时理解文件、视频和图像。
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v/image
     */
    @GetMapping("/test/glm4.5v/image")
    public ResponseEntity<JsonResult<?>> testZhipuaiMultiModelImage() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }
        try {
            ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                    ZhipuaiContentPart.imageUrl("https://cdn.bigmodel.cn/static/logo/register.png"),
                    ZhipuaiContentPart.imageUrl("https://cdn.bigmodel.cn/static/logo/api-key.png"),
                    ZhipuaiContentPart.text("What are the pics talk about?")))
                    .toBuilder().thinking(Map.of("type", "enabled")).build();
            return toVlmResult(zhipuaiApi.chatCompletion(request), "Zhipuai multi-image reply");
        } catch (Exception e) {
            log.error("Error in testZhipuaiMultiModelImage", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage()));
        }
    }

    /**
     * 传入Base64图片，图片理解
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v/base64
     */
    @GetMapping("/test/glm4.5v/base64")
    public ResponseEntity<JsonResult<?>> testZhipuaiBase64Image() throws java.io.IOException {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }
        String file = ClassLoader.getSystemResource("your/path/xxx.png").getFile();
        byte[] bytes = java.nio.file.Files.readAllBytes(new java.io.File(file).toPath());
        String base64 = Base64.getEncoder().encodeToString(bytes);

        try {
            ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                    ZhipuaiContentPart.imageUrl(base64),
                    ZhipuaiContentPart.text("What are the pics talk about?")))
                    .toBuilder().thinking(Map.of("type", "enabled")).build();
            return toVlmResult(zhipuaiApi.chatCompletion(request), "Zhipuai base64-image reply");
        } catch (Exception e) {
            log.error("Error in testZhipuaiBase64Image", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage()));
        }
    }

    /**
     * 视频理解
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v/video
     */
    @GetMapping("/test/glm4.5v/video")
    public ResponseEntity<JsonResult<?>> testZhipuaiMultiModelVideo() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }
        try {
            ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                    ZhipuaiContentPart.videoUrl("https://cdn.bigmodel.cn/agent-demos/lark/113123.mov"),
                    ZhipuaiContentPart.text("What are the video show about?")))
                    .toBuilder().thinking(Map.of("type", "enabled")).build();
            return toVlmResult(zhipuaiApi.chatCompletion(request), "Zhipuai video reply");
        } catch (Exception e) {
            log.error("Error in testZhipuaiMultiModelVideo", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage()));
        }
    }

    /**
     * 文本理解
     * GET http://127.0.0.1:9003/zhipuai/test/glm4.5v/file
     */
    @GetMapping("/test/glm4.5v/file")
    public ResponseEntity<JsonResult<?>> testZhipuaiMultiModelFile() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai service is not available"));
        }
        try {
            ZhipuaiChatCompletionRequest request = vlmRequest(List.of(
                    ZhipuaiContentPart.fileUrl("https://cdn.bigmodel.cn/static/demo/demo2.txt"),
                    ZhipuaiContentPart.fileUrl("https://cdn.bigmodel.cn/static/demo/demo1.pdf"),
                    ZhipuaiContentPart.text("What are the files show about?")))
                    .toBuilder().thinking(Map.of("type", "enabled")).build();
            return toVlmResult(zhipuaiApi.chatCompletion(request), "Zhipuai file reply");
        } catch (Exception e) {
            log.error("Error in testZhipuaiMultiModelFile", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage()));
        }
    }

    /** 构造 VLM 多模态请求：单条用户消息（内容块列表），非流式。 */
    private static ZhipuaiChatCompletionRequest vlmRequest(List<ZhipuaiContentPart> parts) {
        return ZhipuaiChatCompletionRequest.builder()
                .model(VLM_MODEL)
                .messages(List.of(ZhipuaiChatMessage.user(parts)))
                .stream(false)
                .build();
    }

    /** 统一处理 VLM 响应：成功返回 message 对象，失败返回 error。 */
    private static ResponseEntity<JsonResult<?>> toVlmResult(ZhipuaiChatCompletion response, String logPrefix) {
        if (response != null && !response.isError()) {
            Object reply = response.choices() != null && !response.choices().isEmpty()
                    ? response.choices().get(0).message() : null;
            log.info("{}: {}", logPrefix, reply);
            return ResponseEntity.ok(JsonResult.success(reply));
        }
        String error = response != null && response.isError() ? response.error().describe() : "Empty response";
        log.error("Zhipuai VLM call failed: {}", error);
        return ResponseEntity.ok(JsonResult.error(error));
    }

    /**
     * 在 Bean 销毁时关闭线程池
     */
    public void destroy() {
        // shared virtual executor managed by Spring container
    }
}
