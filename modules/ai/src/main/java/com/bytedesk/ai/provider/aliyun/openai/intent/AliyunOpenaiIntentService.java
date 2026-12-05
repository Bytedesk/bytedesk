/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.intent;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * 意图理解（规划 P1）：{@code tongyi-intent-detect-v3}，OpenAI 兼容 {@code POST /chat/completions}。
 *
 * <p>三种模式完全由 System Message 决定：</p>
 * <ul>
 * <li>{@code intent}：{@code You should choose one tag from the tag list:\n{意图 JSON}\njust reply with the chosen tag.}</li>
 * <li>{@code tool_call}：{@code ...The tools you can use are as follows:\n{工具 JSON}\nResponse in NORMAL_MODE.}</li>
 * <li>{@code intent_and_tool_call}：同上但 {@code Response in INTENT_MODE.}，响应为 {@code <tags>/<tool_call>/<content>}</li>
 * </ul>
 *
 * <p>解析遵循官方 {@code parse_text} 示例：三个正则（DOTALL）。{@code <tool_call>} 内可能是单个对象或对象数组；
 * 标签缺失或 JSON 非法时返回 {@code parseError=true} 并保留 {@code raw}，不伪装成功。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/intent-detect-capability
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiIntentService {

    public static final String PATH = "/chat/completions";

    public static final String DEFAULT_MODEL = "tongyi-intent-detect-v3";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String PREFIX = "You are Qwen, created by Alibaba Cloud. You are a helpful assistant.";

    private static final Pattern TAGS = Pattern.compile("<tags>(.*?)</tags>", Pattern.DOTALL);

    private static final Pattern TOOL_CALL = Pattern.compile("<tool_call>(.*?)</tool_call>", Pattern.DOTALL);

    private static final Pattern CONTENT = Pattern.compile("<content>(.*?)</content>", Pattern.DOTALL);

    private static final TypeReference<Map<String, Object>> ARGUMENTS_TYPE = new TypeReference<>() {
    };

    private final AliyunRestClientSupport support;

    public AliyunOpenaiIntentResponse detect(AliyunOpenaiIntentRequest request) {
        validate(request);
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_OPENAI, request.getProviderUid(),
                AliyunOpenaiResponseUrlUtils::normalizeBaseUrl);
        String body;
        try {
            body = MAPPER.writeValueAsString(toBody(request));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize request: " + e.getMessage());
        }
        String raw;
        try {
            raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
        return toResponse(request, raw);
    }

    static void validate(AliyunOpenaiIntentRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        String mode = request.getMode();
        boolean intent = "intent".equals(mode);
        boolean tool = "tool_call".equals(mode) || "intent_and_tool_call".equals(mode);
        if (!intent && !tool) {
            throw AliyunProviderException.invalid("mode must be one of intent | tool_call | intent_and_tool_call");
        }
        if (!StringUtils.hasText(request.getText())) {
            throw AliyunProviderException.invalid("text must not be blank");
        }
        // Only the pure intent mode needs an intent list; the mixed mode follows the official
        // INTENT_MODE template, which carries tools only (the tags come back from the model).
        if (intent && (request.getIntents() == null || request.getIntents().isEmpty())) {
            throw AliyunProviderException.invalid("intents must not be empty for mode " + mode);
        }
        if (tool && (request.getTools() == null || request.getTools().isEmpty())) {
            throw AliyunProviderException.invalid("tools must not be empty for mode " + mode);
        }
        if (request.getHistory() != null) {
            for (AliyunOpenaiIntentRequest.Message message : request.getHistory()) {
                if (message == null || !StringUtils.hasText(message.getRole()) || !StringUtils.hasText(message.getContent())) {
                    throw AliyunProviderException.invalid("history entries must have role and content");
                }
                if (!"user".equals(message.getRole()) && !"assistant".equals(message.getRole())) {
                    throw AliyunProviderException.invalid("history role must be user or assistant");
                }
            }
        }
    }

    /** Build the OpenAI-compatible chat completion body (system + history + current user message). */
    static Map<String, Object> toBody(AliyunOpenaiIntentRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", StringUtils.hasText(request.getModel()) ? request.getModel() : DEFAULT_MODEL);
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt(request)));
        if (request.getHistory() != null) {
            for (AliyunOpenaiIntentRequest.Message message : request.getHistory()) {
                messages.add(Map.of("role", message.getRole(), "content", message.getContent()));
            }
        }
        messages.add(Map.of("role", "user", "content", request.getText()));
        body.put("messages", messages);
        if (request.getMaxTokens() != null) {
            body.put("max_tokens", request.getMaxTokens());
        }
        return body;
    }

    static String systemPrompt(AliyunOpenaiIntentRequest request) {
        if (StringUtils.hasText(request.getSystemPromptOverride())) {
            return request.getSystemPromptOverride();
        }
        if ("intent".equals(request.getMode())) {
            return PREFIX + " \nYou should choose one tag from the tag list:\n"
                    + toJson(request.getIntents()) + "\njust reply with the chosen tag.";
        }
        String modeKeyword = "intent_and_tool_call".equals(request.getMode()) ? "INTENT_MODE" : "NORMAL_MODE";
        return "You are Qwen, created by Alibaba Cloud. You are a helpful assistant. "
                + "You may call one or more tools to assist with the user query. The tools you can use are as follows:\n"
                + toJson(request.getTools()) + "\nResponse in " + modeKeyword + ".";
    }

    private static String toJson(Object value) {
        try {
            // Jackson writes non-ASCII as-is, matching json.dumps(ensure_ascii=False)
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize intents/tools: " + e.getMessage());
        }
    }

    static AliyunOpenaiIntentResponse toResponse(AliyunOpenaiIntentRequest request, String raw) {
        String content = extractContent(raw);
        AliyunOpenaiIntentResponse response = parse(request.getMode(), content);
        JsonNode root = readTree(raw);
        if (root != null) {
            response.setRequestId(root.path("request_id").asText(null));
        }
        return response;
    }

    /** Parse the model output ({@code choices[0].message.content}) following the official parse_text example. */
    static AliyunOpenaiIntentResponse parse(String mode, String content) {
        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentResponse();
        response.setMode(mode);
        String text = content == null ? "" : content.trim();
        response.setRaw(text);
        if ("intent".equals(mode)) {
            if (!StringUtils.hasText(text)) {
                response.setParseError(true);
            } else {
                response.setIntent(text);
            }
            return response;
        }
        Matcher tags = TAGS.matcher(text);
        if (tags.find()) {
            response.setIntent(tags.group(1).trim());
        }
        Matcher toolCall = TOOL_CALL.matcher(text);
        boolean toolCallFound = toolCall.find();
        if (toolCallFound) {
            String inner = toolCall.group(1).trim();
            try {
                JsonNode node = MAPPER.readTree(inner);
                List<AliyunOpenaiIntentResponse.ToolCall> calls = new ArrayList<>();
                if (node != null && node.isArray()) {
                    for (JsonNode item : node) {
                        if (item == null || !item.isObject()) {
                            throw new IllegalStateException("tool_call array item must be an object");
                        }
                        calls.add(toToolCall(item));
                    }
                } else if (node != null && node.isObject()) {
                    calls.add(toToolCall(node));
                } else {
                    response.setParseError(true);
                    return response;
                }
                response.setToolCalls(calls);
            } catch (Exception e) {
                response.setParseError(true);
                return response;
            }
        } else {
            response.setParseError(true);
            return response;
        }
        Matcher contentMatcher = CONTENT.matcher(text);
        if (contentMatcher.find()) {
            response.setContent(contentMatcher.group(1).trim());
        }
        return response;
    }

    private static AliyunOpenaiIntentResponse.ToolCall toToolCall(JsonNode item) {
        String name = item.path("name").asText("");
        Map<String, Object> arguments = null;
        JsonNode argumentsNode = item.get("arguments");
        if (argumentsNode != null && !argumentsNode.isNull()) {
            arguments = MAPPER.convertValue(argumentsNode, ARGUMENTS_TYPE);
        }
        if (!StringUtils.hasText(name)) {
            throw new IllegalStateException("tool_call item must have a name");
        }
        return new AliyunOpenaiIntentResponse.ToolCall(name, arguments);
    }

    /** Extract {@code choices[0].message.content} from the upstream JSON. */
    static String extractContent(String raw) {
        JsonNode root = readTree(raw);
        if (root == null) {
            return null;
        }
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (content.isMissingNode() || content.isNull()) {
            return null;
        }
        return content.asText();
    }

    private static JsonNode readTree(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return MAPPER.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }
}
