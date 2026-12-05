/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.response;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.ArkServiceFactory;
import com.bytedesk.ai.provider.volcengine.SpringAIVolcengineChatConfig;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.ContentPart;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.ContextEdit;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.FunctionToolDef;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.InputItem;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.TextFormat;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseResult.FunctionCall;
import com.volcengine.ark.runtime.models.responses.ClearThinking;
import com.volcengine.ark.runtime.models.responses.ClearThinkingKeep;
import com.volcengine.ark.runtime.models.responses.ClearToolUses;
import com.volcengine.ark.runtime.models.responses.ClearToolUsesInputs;
import com.volcengine.ark.runtime.models.responses.ContentItem;
import com.volcengine.ark.runtime.models.responses.ContentItemAudio;
import com.volcengine.ark.runtime.models.responses.ContentItemFile;
import com.volcengine.ark.runtime.models.responses.ContentItemImage;
import com.volcengine.ark.runtime.models.responses.ContentItemText;
import com.volcengine.ark.runtime.models.responses.ContentItemVideo;
import com.volcengine.ark.runtime.models.responses.ContentItemType;
import com.volcengine.ark.runtime.models.responses.ContextManagement;
import com.volcengine.ark.runtime.models.responses.Edit;
import com.volcengine.ark.runtime.models.responses.EditType;
import com.volcengine.ark.runtime.models.responses.FunctionTool;
import com.volcengine.ark.runtime.models.responses.ImageDetail;
import com.volcengine.ark.runtime.models.responses.IncompleteDetails;
import com.volcengine.ark.runtime.models.responses.ItemEasyMessage;
import com.volcengine.ark.runtime.models.responses.ItemDoubaoAppCall;
import com.volcengine.ark.runtime.models.responses.ItemFunctionImageProcess;
import com.volcengine.ark.runtime.models.responses.ItemFunctionKnowledgeSearch;
import com.volcengine.ark.runtime.models.responses.ItemFunctionMcpApprovalRequest;
import com.volcengine.ark.runtime.models.responses.ItemFunctionMcpApprovalResponse;
import com.volcengine.ark.runtime.models.responses.ItemFunctionMcpCall;
import com.volcengine.ark.runtime.models.responses.ItemFunctionMcpListTools;
import com.volcengine.ark.runtime.models.responses.ItemFunctionToolCall;
import com.volcengine.ark.runtime.models.responses.ItemFunctionToolCallOutput;
import com.volcengine.ark.runtime.models.responses.ItemFunctionWebSearch;
import com.volcengine.ark.runtime.models.responses.ItemOutputMessage;
import com.volcengine.ark.runtime.models.responses.ItemReasoning;
import com.volcengine.ark.runtime.models.responses.ItemStatus;
import com.volcengine.ark.runtime.models.responses.ItemType;
import com.volcengine.ark.runtime.models.responses.ListInputItemsResponse;
import com.volcengine.ark.runtime.models.responses.MessageContent;
import com.volcengine.ark.runtime.models.responses.MessageRole;
import com.volcengine.ark.runtime.models.responses.OutputContentItem;
import com.volcengine.ark.runtime.models.responses.OutputContentItemReasoningText;
import com.volcengine.ark.runtime.models.responses.OutputContentItemText;
import com.volcengine.ark.runtime.models.responses.OutputItem;
import com.volcengine.ark.runtime.models.responses.Reasoning;
import com.volcengine.ark.runtime.models.responses.ReasoningEffort;
import com.volcengine.ark.runtime.models.responses.ReasoningSummaryPart;
import com.volcengine.ark.runtime.models.responses.Response;
import com.volcengine.ark.runtime.models.responses.ResponseCompletedEvent;
import com.volcengine.ark.runtime.models.responses.ResponseErrorEvent;
import com.volcengine.ark.runtime.models.responses.ResponseFailedEvent;
import com.volcengine.ark.runtime.models.responses.ResponseFunctionCallArgumentsDeltaEvent;
import com.volcengine.ark.runtime.models.responses.ResponseIncompleteEvent;
import com.volcengine.ark.runtime.models.responses.ResponseReasoningSummaryTextDeltaEvent;
import com.volcengine.ark.runtime.models.responses.ResponseReasoningTextDeltaEvent;
import com.volcengine.ark.runtime.models.responses.ResponseStatus;
import com.volcengine.ark.runtime.models.responses.ResponseStreamEvent;
import com.volcengine.ark.runtime.models.responses.ResponseTextDeltaEvent;
import com.volcengine.ark.runtime.models.responses.ResponseTextConfig;
import com.volcengine.ark.runtime.models.responses.ResponseTranscriptionTextDeltaEvent;
import com.volcengine.ark.runtime.models.responses.ResponseUsage;
import com.volcengine.ark.runtime.models.responses.ResponseError;
import com.volcengine.ark.runtime.models.responses.ResponsesInput;
import com.volcengine.ark.runtime.models.responses.ResponsesRequest;
import com.volcengine.ark.runtime.models.responses.TextFormatType;
import com.volcengine.ark.runtime.models.responses.Thinking;
import com.volcengine.ark.runtime.models.responses.ThinkingMode;
import com.volcengine.ark.runtime.models.responses.ThinkingTurnsParam;
import com.volcengine.ark.runtime.models.responses.Tool;
import com.volcengine.ark.runtime.models.responses.ToolChoice;
import com.volcengine.ark.runtime.models.responses.ToolChoiceFunction;
import com.volcengine.ark.runtime.models.responses.ToolChoiceOptions;
import com.volcengine.ark.runtime.models.responses.ToolType;
import com.volcengine.ark.runtime.models.responses.ToolUsesKeep;
import com.volcengine.ark.runtime.models.responses.ToolUsesTrigger;
import com.volcengine.ark.runtime.models.responses.TypedToolChoiceType;
import com.volcengine.ark.runtime.service.ArkApi;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 Responses API REST 服务
 *
 * <p>基于方舟官方 SDK（{@code com.volcengine:ark-runtime}）的
 * {@code POST /api/v3/responses}（同步 / 流式）、
 * {@code GET /api/v3/responses/{id}}（详情）、
 * {@code GET /api/v3/responses/{id}/input_items}（输入项列表，分页）、
 * {@code DELETE /api/v3/responses/{id}}（窗口截断）。
 * 客户端经 {@link ArkServiceFactory} 构建。</p>
 *
 * <p>覆盖能力：文本生成、多轮上下文（previous_response_id）、深度思考（thinking / reasoning.effort）、
 * 工具调用（Function Calling 两轮交互）、结构化输出（text.format）、上下文编辑（context_management）、
 * 流式输出（含生命周期 / 工具调用 / 语音转写 / 错误事件）。</p>
 *
 * <ul>
 * <li>创建：https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api</li>
 * <li>详情：https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api</li>
 * <li>输入项列表：https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api</li>
 * <li>删除：https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api</li>
 * <li>Output Item 与文本回答：https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text</li>
 * </ul>
 *
 * <p>api-key 复用 {@code spring.ai.volcengine.api-key}；base-url 复用 {@code spring.ai.volcengine.base-url}
 * （经 {@link SpringAIVolcengineChatConfig#normalizeBaseUrl} 去掉 /api/v3 后交给 SDK）。</p>
 */
@Slf4j
@Service
public class ArkResponseService {

    private static final Set<String> THINKING_TYPES = Set.of(
            ArkResponseRequest.THINKING_ENABLED, ArkResponseRequest.THINKING_DISABLED, ArkResponseRequest.THINKING_AUTO);

    private static final Set<String> EFFORTS = Set.of(
            ArkResponseRequest.EFFORT_NONE, ArkResponseRequest.EFFORT_MINIMAL, ArkResponseRequest.EFFORT_LOW,
            ArkResponseRequest.EFFORT_MEDIUM, ArkResponseRequest.EFFORT_HIGH, ArkResponseRequest.EFFORT_XHIGH,
            ArkResponseRequest.EFFORT_MAX);

    private static final Set<String> FORMATS = Set.of(
            ArkResponseRequest.FORMAT_TEXT, ArkResponseRequest.FORMAT_JSON_OBJECT, ArkResponseRequest.FORMAT_JSON_SCHEMA);

    private static final Set<String> EDIT_TYPES = Set.of(
            ArkResponseRequest.EDIT_CLEAR_THINKING, ArkResponseRequest.EDIT_CLEAR_TOOL_USES);

    private final ArkApi arkApi;

    private final String apiKey;

    public ArkResponseService(
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
        String resolvedBaseUrl = StringUtils.hasText(baseUrl)
                ? SpringAIVolcengineChatConfig.normalizeBaseUrl(baseUrl)
                : "https://ark.cn-beijing.volces.com";
        this.arkApi = ArkServiceFactory.createApi(this.apiKey != null ? this.apiKey : "", resolvedBaseUrl,
                ArkServiceFactory.responsesObjectMapper());
    }

    /** 是否已配置 API Key（未配置时接口不可用，不会抛出异常） */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    // =====================================================================================
    // 同步调用
    // =====================================================================================

    /**
     * 同步调用 Responses API。
     *
     * @param request 请求（input / inputItems 至少一项）
     * @return 提炼后的结果（文本 + 思考摘要 + 工具调用 + token 用量）
     * @throws IllegalArgumentException 参数不满足约束
     * @throws IllegalStateException    未配置 API Key
     * @throws com.volcengine.ark.runtime.exception.ArkHttpException 方舟接口调用失败
     */
    public ArkResponseResult create(ArkResponseRequest request) {
        return create(request, Map.of());
    }

    /**
     * 带自定义请求头的同步调用（内置工具 Beta 阶段需要 {@code ark-beta-*} 头，见 tool 子包）。
     *
     * @param request 请求
     * @param headers 追加到 /api/v3/responses 的 HTTP 头（Retrofit @HeaderMap），可为空
     */
    public ArkResponseResult create(ArkResponseRequest request, Map<String, String> headers) {
        validate(request);
        requireAvailable();
        ResponsesRequest sdkRequest = buildSdkRequest(request);
        sdkRequest.setStream(false);
        long start = System.currentTimeMillis();
        Response response = ArkServiceFactory.execute(
                arkApi.createResponse(sdkRequest, sdkRequest.getModel(), headers));
        log.debug("Volcengine response created: id={}, status={}, elapsed={}ms",
                response.getId(), statusValue(response.getStatus()), System.currentTimeMillis() - start);
        return toResult(response);
    }

    /** 便捷重载：纯文本输入。 */
    public ArkResponseResult create(String input) {
        return create(ArkResponseRequest.builder().input(input).build());
    }

    /** 便捷重载：纯文本输入 + 系统指令。 */
    public ArkResponseResult create(String input, String instructions) {
        return create(ArkResponseRequest.builder().input(input).instructions(instructions).build());
    }

    /**
     * 便捷重载：回传工具结果并生成最终回答（工具调用第二轮）。
     *
     * @param previousResponseId 上一轮 Response id
     * @param callId             上一轮 function_call.call_id
     * @param output             工具执行结果（JSON 字符串）
     */
    public ArkResponseResult submitToolOutput(String previousResponseId, String callId, String output) {
        return create(ArkResponseRequest.builder()
                .previousResponseId(previousResponseId)
                .inputItems(List.of(InputItem.ofFunctionCallOutput(callId, output)))
                .build());
    }

    // =====================================================================================
    // 流式调用
    // =====================================================================================

    /**
     * 流式事件回调：{@code onText} 接收 output_text 增量，{@code onReasoning} 接收思考摘要增量，
     * {@code onComplete} 在收到最终 Response 时触发（含 usage）。
     */
    public interface StreamListener {

        /** 输出文本增量 */
        default void onText(String delta) {
        }

        /** 思考摘要增量 */
        default void onReasoning(String delta) {
        }

        /** 函数调用参数增量（response.function_call_arguments.delta） */
        default void onFunctionCallArguments(String itemId, Long outputIndex, String delta) {
        }

        /** 语音转写文本增量（response.transcription_text.delta，含起止毫秒） */
        default void onTranscription(String delta, Long transcriptionIndex, Long startTime, Long endTime) {
        }

        /**
         * 所有事件（含上述已分类事件）都会额外回调一次，携带事件摘要 {@link ArkResponseStreamEvent}，
         * 便于 SSE 端按 category / type 透传生命周期、内置工具、错误等事件。
         */
        default void onEvent(ArkResponseStreamEvent event) {
        }

        /** 流结束，携带完整 Response（可能为 null，若上游未发 completed 事件） */
        default void onComplete(ArkResponseResult result) {
        }

        /** 出错 */
        default void onError(Throwable error) {
        }
    }

    /**
     * 流式调用 Responses API（阻塞直到流结束）。
     *
     * <p>事件类型：{@code response.output_text.delta} / {@code response.reasoning_summary_text.delta} /
     * {@code response.completed}。深度思考开启时包间延迟较高，调用方应设置足够超时。</p>
     *
     * @param request  请求
     * @param listener 事件回调
     * @return 最终结果（含完整文本与 usage）
     */
    public ArkResponseResult createStream(ArkResponseRequest request, StreamListener listener) {
        return createStream(request, listener, Map.of());
    }

    /**
     * 带自定义请求头的流式调用（内置工具 Beta 阶段需要 {@code ark-beta-*} 头，见 tool 子包）。
     *
     * @param request  请求
     * @param listener 事件回调
     * @param headers  追加到 /api/v3/responses 的 HTTP 头，可为空
     */
    public ArkResponseResult createStream(ArkResponseRequest request, StreamListener listener,
            Map<String, String> headers) {
        validate(request);
        requireAvailable();
        Assert.notNull(listener, "listener must not be null");

        ResponsesRequest sdkRequest = buildSdkRequest(request);
        sdkRequest.setStream(true);
        StreamAggregator aggregator = new StreamAggregator(listener);

        ArkServiceFactory.stream(arkApi.streamResponse(sdkRequest, sdkRequest.getModel(), headers),
                ResponseStreamEvent.class)
                .blockingSubscribe(aggregator::handle, errorThrown -> {
                    aggregator.error = errorThrown;
                    listener.onError(errorThrown);
                });

        if (aggregator.error != null) {
            throw aggregator.error instanceof RuntimeException re ? re : new RuntimeException(aggregator.error);
        }
        ArkResponseResult finalResult = aggregator.buildResult();
        listener.onComplete(finalResult);
        return finalResult;
    }

    /**
     * 流式事件聚合器：逐事件回调 listener，并累积文本 / 思考 / 最终 Response。
     *
     * <p>终止事件有三种：{@code response.completed}（正常）、{@code response.incomplete}（未完成，
     * 如超出 max_output_tokens）、{@code response.failed}（失败）；{@code error} 为服务端错误事件，
     * 统一转为 onError。</p>
     */
    static final class StreamAggregator {

        private final StreamListener listener;

        private final StringBuilder text = new StringBuilder();

        private final StringBuilder reasoning = new StringBuilder();

        private ArkResponseResult result;

        private Throwable error;

        StreamAggregator(StreamListener listener) {
            this.listener = listener;
        }

        void handle(ResponseStreamEvent event) {
            if (event == null) {
                return;
            }
            // 先分发已分类事件，再统一回调 onEvent（携带摘要）
            if (event instanceof ResponseTextDeltaEvent e) {
                if (StringUtils.hasLength(e.getDelta())) {
                    text.append(e.getDelta());
                    listener.onText(e.getDelta());
                }
            } else if (event instanceof ResponseReasoningSummaryTextDeltaEvent e) {
                if (StringUtils.hasLength(e.getDelta())) {
                    reasoning.append(e.getDelta());
                    listener.onReasoning(e.getDelta());
                }
            } else if (event instanceof ResponseReasoningTextDeltaEvent e) {
                if (StringUtils.hasLength(e.getDelta())) {
                    reasoning.append(e.getDelta());
                    listener.onReasoning(e.getDelta());
                }
            } else if (event instanceof ResponseFunctionCallArgumentsDeltaEvent e) {
                if (StringUtils.hasLength(e.getDelta())) {
                    listener.onFunctionCallArguments(e.getItemId(), e.getOutputIndex(), e.getDelta());
                }
            } else if (event instanceof ResponseTranscriptionTextDeltaEvent e) {
                if (StringUtils.hasLength(e.getDelta())) {
                    listener.onTranscription(e.getDelta(), e.getTranscriptionIndex(), e.getStartTime(), e.getEndTime());
                }
            } else if (event instanceof ResponseCompletedEvent e) {
                result = toResult(e.getResponse());
            } else if (event instanceof ResponseIncompleteEvent e) {
                result = toResult(e.getResponse());
            } else if (event instanceof ResponseFailedEvent e) {
                result = toResult(e.getResponse());
            } else if (event instanceof ResponseErrorEvent e) {
                // 服务端错误事件（见 audio-and-errors）：记为失败结果并回调 onError
                ArkResponseResult failed = new ArkResponseResult();
                failed.setStatus("failed");
                ArkResponseResult.ResponseError re = new ArkResponseResult.ResponseError();
                re.setCode(e.getCode());
                re.setMessage(e.getMessage());
                failed.setError(re);
                result = failed;
                listener.onError(new ArkResponseException(e.getCode(), e.getMessage(), e.getParam()));
            }
            listener.onEvent(toStreamEvent(event));
        }

        ArkResponseResult buildResult() {
            if (result != null) {
                return result;
            }
            // 上游未发 completed 事件时，用已累积的增量兜底
            ArkResponseResult fallback = new ArkResponseResult();
            fallback.setText(text.toString());
            if (!reasoning.isEmpty()) {
                fallback.setReasoningSummary(reasoning.toString());
            }
            fallback.setStatus("completed");
            return fallback;
        }
    }

    /** 服务端 {@code error} 流事件（code / message / param），区别于传输层 ArkHttpException。 */
    public static class ArkResponseException extends RuntimeException {

        private final String code;

        private final String param;

        public ArkResponseException(String code, String message, String param) {
            super(StringUtils.hasText(code) ? code + ": " + message : message);
            this.code = code;
            this.param = param;
        }

        public String getCode() {
            return code;
        }

        public String getParam() {
            return param;
        }
    }

    /**
     * 将 SDK 流事件转为摘要：category / type / 序列号 / item_id / output_index / delta / 错误字段 + 原始 JSON。
     *
     * <p>公共字段直接从原始 JSON（snake_case）提取，不依赖具体 SDK 子类型，
     * 避免 60+ 事件类逐一 instanceof。</p>
     */
    @SuppressWarnings("unchecked")
    static ArkResponseStreamEvent toStreamEvent(ResponseStreamEvent event) {
        ArkResponseStreamEvent summary = new ArkResponseStreamEvent();
        String type = event.getType() != null ? event.getType().getValue() : null;
        summary.setType(type);
        summary.setCategory(categoryOf(type));
        Object raw = toRawJson(event);
        summary.setRaw(raw);
        if (raw instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            summary.setSequenceNumber(longValue(map.get("sequence_number")));
            summary.setItemId(stringValue(map.get("item_id")));
            summary.setOutputIndex(longValue(map.get("output_index")));
            summary.setDelta(stringValue(map.get("delta")));
            summary.setTranscriptionIndex(longValue(map.get("transcription_index")));
            summary.setStartTime(longValue(map.get("start_time")));
            summary.setEndTime(longValue(map.get("end_time")));
            summary.setCode(stringValue(map.get("code")));
            summary.setMessage(stringValue(map.get("message")));
            summary.setParam(stringValue(map.get("param")));
        }
        return summary;
    }

    private static Long longValue(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static String stringValue(Object value) {
        return value instanceof String s ? s : null;
    }

    /** 按事件类型归类：lifecycle / text / reasoning / function_call / transcription / tool / error。 */
    static String categoryOf(String type) {
        if (!StringUtils.hasText(type)) {
            return ArkResponseStreamEvent.CATEGORY_TOOL;
        }
        if ("error".equals(type)) {
            return ArkResponseStreamEvent.CATEGORY_ERROR;
        }
        if (type.startsWith("response.output_text.")) {
            return ArkResponseStreamEvent.CATEGORY_TEXT;
        }
        if (type.startsWith("response.reasoning_summary") || type.startsWith("response.reasoning_text")
                || type.startsWith("response.reasoning_raw_text") || "response.content_part.added".equals(type)
                || "response.content_part.done".equals(type)) {
            return ArkResponseStreamEvent.CATEGORY_REASONING;
        }
        if (type.startsWith("response.function_call_arguments.")) {
            return ArkResponseStreamEvent.CATEGORY_FUNCTION_CALL;
        }
        if (type.startsWith("response.transcription_")) {
            return ArkResponseStreamEvent.CATEGORY_TRANSCRIPTION;
        }
        if (type.equals("response.created") || type.equals("response.in_progress") || type.equals("response.completed")
                || type.equals("response.incomplete") || type.equals("response.failed")
                || type.startsWith("response.output_item.")) {
            return ArkResponseStreamEvent.CATEGORY_LIFECYCLE;
        }
        return ArkResponseStreamEvent.CATEGORY_TOOL;
    }

    /** 便捷重载：纯文本流式，仅回调文本增量。 */
    public ArkResponseResult createStream(String input, Consumer<String> onText) {
        return createStream(ArkResponseRequest.builder().input(input).build(), new StreamListener() {
            @Override
            public void onText(String delta) {
                onText.accept(delta);
            }
        });
    }

    // =====================================================================================
    // 响应管理：查询 / 删除（窗口截断）
    // =====================================================================================

    /** 查询 Response（store=true 时可查）。若 Response 仍在生成中，接口返回错误码。 */
    public ArkResponseResult retrieve(String responseId) {
        Assert.hasText(responseId, "responseId must not be blank");
        requireAvailable();
        return toResult(ArkServiceFactory.execute(arkApi.getResponse(responseId, Map.of())));
    }

    /** 删除 Response（用于窗口截断：删除后其后的 previous_response_id 链将不再包含该轮）。 */
    public boolean delete(String responseId) {
        Assert.hasText(responseId, "responseId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteResponse(responseId, Map.of())) != null;
    }

    /**
     * 查询 Response 输入项列表（分页）：返回创建时传入的 input 以及 previous_response_id 关联的历史输入项。
     *
     * @param responseId Response id
     * @param after      起始游标：返回该 id 之后的输入项（向后翻页），可为空
     * @param before     结束游标：返回该 id 之前的输入项（向前翻页），可为空
     * @param limit      单页数量 [1, 100]，默认 20；为空时由服务端取默认值
     * @param order      排序：asc / desc，默认 desc；为空时由服务端取默认值
     * @param include    附加返回字段，目前仅支持 {@code message.input_image.image_url}，可为空
     */
    public ArkResponseInputItemsResult listInputItems(String responseId, String after, String before,
            Integer limit, String order, List<String> include) {
        Assert.hasText(responseId, "responseId must not be blank");
        requireAvailable();
        if (limit != null) {
            Assert.isTrue(limit >= 1 && limit <= 100, "limit must be in [1, 100] but was " + limit);
        }
        if (StringUtils.hasText(order)) {
            Assert.isTrue("asc".equals(order) || "desc".equals(order), "order must be asc or desc but was " + order);
        }
        ListInputItemsResponse page = ArkServiceFactory.execute(
                arkApi.listResponseInputItems(responseId, after, before, limit, order, include, Map.of()));
        return toInputItemsResult(responseId, page);
    }

    /** 查询 Response 输入项列表（服务端默认分页：limit=20，order=desc）。 */
    public ArkResponseInputItemsResult listInputItems(String responseId) {
        return listInputItems(responseId, null, null, null, null, null);
    }

    static ArkResponseInputItemsResult toInputItemsResult(String responseId, ListInputItemsResponse page) {
        Assert.notNull(page, "input items page must not be null");
        ArkResponseInputItemsResult result = new ArkResponseInputItemsResult();
        result.setResponseId(responseId);
        result.setObject(page.getObject() != null ? page.getObject().getValue() : "list");
        result.setFirstId(page.getFirstId());
        result.setLastId(page.getLastId());
        result.setHasMore(page.getHasMore());
        List<Object> data = new ArrayList<>();
        if (page.getData() != null) {
            for (com.volcengine.ark.runtime.models.responses.InputItem item : page.getData()) {
                if (item == null) {
                    continue;
                }
                data.add(toRawJson(item));
            }
        }
        result.setData(data);
        return result;
    }

    /** 经 SDK mapper 序列化为 snake_case JSON 后再读回为通用结构，避免绑定 SDK 具体子类型。 */
    private static Object toRawJson(Object value) {
        try {
            return ArkServiceFactory.responsesObjectMapper()
                    .readValue(ArkServiceFactory.responsesObjectMapper().writeValueAsString(value), Object.class);
        } catch (Exception e) {
            log.debug("Failed to serialize {}", value.getClass().getSimpleName(), e);
            return null;
        }
    }

    // =====================================================================================
    // 请求构建
    // =====================================================================================

    ResponsesRequest buildSdkRequest(ArkResponseRequest request) {
        ResponsesRequest.Builder builder = ResponsesRequest.builder().model(request.getModel());

        // input：字符串 或 input_items 数组
        if (StringUtils.hasText(request.getInput())) {
            builder.input(ResponsesInput.ofString(request.getInput()));
        } else if (request.getInputItems() != null && !request.getInputItems().isEmpty()) {
            List<com.volcengine.ark.runtime.models.responses.InputItem> items = new ArrayList<>();
            for (InputItem item : request.getInputItems()) {
                items.add(toSdkInputItem(item));
            }
            builder.input(ResponsesInput.ofList(items));
        }

        if (StringUtils.hasText(request.getInstructions())) {
            builder.instructions(request.getInstructions());
        }
        if (StringUtils.hasText(request.getPreviousResponseId())) {
            builder.previousResponseId(request.getPreviousResponseId());
        }
        if (request.getStore() != null) {
            builder.store(request.getStore());
        }
        if (request.getMaxOutputTokens() != null) {
            builder.maxOutputTokens(request.getMaxOutputTokens());
        }
        if (request.getTemperature() != null) {
            builder.temperature(request.getTemperature());
        }
        if (request.getTopP() != null) {
            builder.topP(request.getTopP());
        }
        if (request.getThinking() != null && StringUtils.hasText(request.getThinking().getType())) {
            builder.thinking(Thinking.builder().type(ThinkingMode.fromValue(request.getThinking().getType())).build());
        }
        if (request.getReasoning() != null && StringUtils.hasText(request.getReasoning().getEffort())) {
            builder.reasoning(Reasoning.builder().effort(ReasoningEffort.fromValue(request.getReasoning().getEffort())).build());
        }
        if (request.getText() != null && request.getText().getFormat() != null) {
            builder.text(ResponseTextConfig.builder().format(toSdkTextFormat(request.getText().getFormat())).build());
        }
        // 预构建的 SDK 工具（内置工具）优先；否则按自定义函数定义构建
        if (request.getSdkTools() != null && !request.getSdkTools().isEmpty()) {
            builder.tools(request.getSdkTools());
        } else if (request.getTools() != null && !request.getTools().isEmpty()) {
            List<Tool> tools = new ArrayList<>();
            for (FunctionToolDef def : request.getTools()) {
                tools.add(FunctionTool.builder()
                        .type(ToolType.FUNCTION)
                        .name(def.getName())
                        .description(def.getDescription())
                        .parameters(def.getParameters())
                        .build());
            }
            builder.tools(tools);
        }
        if (request.getToolChoice() != null) {
            builder.toolChoice(toSdkToolChoice(request.getToolChoice()));
        }
        if (request.getMaxToolCalls() != null) {
            builder.maxToolCalls(request.getMaxToolCalls());
        }
        if (request.getContextManagement() != null && request.getContextManagement().getEdits() != null) {
            List<Edit> edits = new ArrayList<>();
            for (ContextEdit edit : request.getContextManagement().getEdits()) {
                edits.add(toSdkEdit(edit));
            }
            builder.contextManagement(ContextManagement.builder().edits(edits).build());
        }
        return builder.build();
    }

    private static com.volcengine.ark.runtime.models.responses.InputItem toSdkInputItem(InputItem item) {
        Assert.notNull(item, "input item must not be null");
        // function_call_output：工具结果回传
        if ("function_call_output".equals(item.getType())) {
            Assert.hasText(item.getCallId(), "function_call_output.call_id must not be blank");
            return ItemFunctionToolCallOutput.builder()
                    .callId(item.getCallId())
                    .output(MessageContent.ofString(item.getOutput() == null ? "" : String.valueOf(item.getOutput())))
                    .build();
        }
        // mcp_approval_response：MCP 审批第二轮（callId 复用为 approval_request_id，output 为 approve 布尔值）
        if ("mcp_approval_response".equals(item.getType())) {
            Assert.hasText(item.getCallId(), "mcp_approval_response.call_id (approval_request_id) must not be blank");
            boolean approve = item.getOutput() instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(item.getOutput()));
            return ItemFunctionMcpApprovalResponse.builder()
                    .approvalRequestId(item.getCallId())
                    .approve(approve)
                    .reason(item.getReason())
                    .build();
        }
        // 普通消息
        Assert.hasText(item.getRole(), "input item role must not be blank (or type=function_call_output / mcp_approval_response)");
        MessageContent content;
        if (item.getContent() instanceof List<?> parts) {
            List<ContentItem> contentItems = new ArrayList<>();
            for (Object part : parts) {
                if (part instanceof ContentPart cp) {
                    contentItems.add(toSdkContentItem(cp));
                } else if (part instanceof Map<?, ?> m) {
                    // 允许前端直接以 JSON 对象传 content 项：按 type 分发
                    contentItems.add(toSdkContentItem(fromMap(m)));
                } else if (part instanceof String s) {
                    contentItems.add(ContentItemText.builder().type(ContentItemType.INPUT_TEXT).text(s).build());
                }
            }
            content = MessageContent.ofList(contentItems);
        } else {
            content = MessageContent.ofString(item.getContent() == null ? "" : String.valueOf(item.getContent()));
        }
        return ItemEasyMessage.builder().role(MessageRole.fromValue(item.getRole())).content(content).build();
    }

    private static ContentItem toSdkContentItem(ContentPart cp) {
        String type = StringUtils.hasText(cp.getType()) ? cp.getType() : "input_text";
        switch (type) {
            case "input_text" -> {
                return ContentItemText.builder().type(ContentItemType.INPUT_TEXT).text(cp.getText()).build();
            }
            case "input_image" -> {
                ContentItemImage.Builder b = ContentItemImage.builder().type(ContentItemType.INPUT_IMAGE);
                if (StringUtils.hasText(cp.getFileId())) {
                    b.fileId(cp.getFileId());
                } else {
                    b.imageUrl(cp.getImageUrl());
                }
                if (StringUtils.hasText(cp.getDetail())) {
                    b.detail(ImageDetail.fromValue(cp.getDetail()));
                }
                return b.build();
            }
            case "input_video" -> {
                ContentItemVideo.Builder b = ContentItemVideo.builder().type(ContentItemType.INPUT_VIDEO);
                if (StringUtils.hasText(cp.getFileId())) {
                    b.fileId(cp.getFileId());
                } else {
                    b.videoUrl(cp.getVideoUrl());
                }
                if (cp.getFps() != null) {
                    b.fps(cp.getFps());
                }
                return b.build();
            }
            case "input_file" -> {
                ContentItemFile.Builder b = ContentItemFile.builder().type(ContentItemType.INPUT_FILE);
                if (StringUtils.hasText(cp.getFileId())) {
                    b.fileId(cp.getFileId());
                } else if (StringUtils.hasText(cp.getFileData())) {
                    b.fileData(cp.getFileData());
                } else {
                    b.fileUrl(cp.getFileUrl());
                }
                if (StringUtils.hasText(cp.getFilename())) {
                    b.filename(cp.getFilename());
                }
                return b.build();
            }
            case "input_audio" -> {
                ContentItemAudio.Builder b = ContentItemAudio.builder().type(ContentItemType.INPUT_AUDIO);
                if (StringUtils.hasText(cp.getFileId())) {
                    b.fileId(cp.getFileId());
                } else {
                    b.audioUrl(cp.getAudioUrl());
                }
                return b.build();
            }
            default -> throw new IllegalArgumentException("unsupported content part type: " + type);
        }
    }

    @SuppressWarnings("unchecked")
    private static ContentPart fromMap(Map<?, ?> m) {
        Map<String, Object> map = (Map<String, Object>) m;
        ContentPart cp = new ContentPart();
        cp.setType((String) map.get("type"));
        cp.setText((String) map.get("text"));
        cp.setImageUrl((String) map.get("image_url"));
        cp.setVideoUrl((String) map.get("video_url"));
        cp.setFps(map.get("fps") instanceof Number n ? n.doubleValue() : null);
        cp.setFileUrl((String) map.get("file_url"));
        cp.setFileData((String) map.get("file_data"));
        cp.setFilename((String) map.get("filename"));
        cp.setAudioUrl((String) map.get("audio_url"));
        cp.setFileId((String) map.get("file_id"));
        cp.setDetail((String) map.get("detail"));
        return cp;
    }

    private static com.volcengine.ark.runtime.models.responses.TextFormat toSdkTextFormat(TextFormat format) {
        Assert.hasText(format.getType(), "text.format.type must not be blank");
        Assert.isTrue(FORMATS.contains(format.getType()),
                "text.format.type must be one of " + FORMATS + " but was " + format.getType());
        com.volcengine.ark.runtime.models.responses.TextFormat.Builder b =
                com.volcengine.ark.runtime.models.responses.TextFormat.builder()
                        .type(TextFormatType.fromValue(format.getType()));
        if (StringUtils.hasText(format.getName())) {
            b.name(format.getName());
        }
        if (format.getSchema() != null) {
            b.schema(format.getSchema());
        }
        if (format.getStrict() != null) {
            b.strict(format.getStrict());
        }
        return b.build();
    }

    private static Edit toSdkEdit(ContextEdit edit) {
        Assert.notNull(edit, "context edit must not be null");
        Assert.hasText(edit.getType(), "context edit type must not be blank");
        Assert.isTrue(EDIT_TYPES.contains(edit.getType()),
                "context edit type must be one of " + EDIT_TYPES + " but was " + edit.getType());
        if (ArkResponseRequest.EDIT_CLEAR_THINKING.equals(edit.getType())) {
            ClearThinking.Builder b = ClearThinking.builder().type(EditType.CLEAR_THINKING);
            if (edit.getKeep() instanceof String s && "all".equals(s)) {
                b.keep(ClearThinkingKeep.builder().all(ClearThinkingKeep.AllEnum.ALL).build());
            } else if (edit.getKeep() instanceof Map<?, ?> m) {
                Integer value = m.get("value") instanceof Number n ? n.intValue() : null;
                Assert.isTrue(value != null && value > 0, "clear_thinking.keep.value must be a number > 0");
                b.keep(ClearThinkingKeep.builder()
                        .thinkingTurnParams(ThinkingTurnsParam.builder()
                                .type(ThinkingTurnsParam.TypeEnum.THINKING_TURNS).value(value).build())
                        .build());
            } else if (edit.getKeep() != null) {
                throw new IllegalArgumentException(
                        "clear_thinking.keep must be \"all\" or {\"type\":\"thinking_turns\",\"value\":N}");
            }
            return b.build();
        }
        // clear_tool_uses
        ClearToolUses.Builder b = ClearToolUses.builder().type(EditType.CLEAR_TOOL_USES);
        if (edit.getTrigger() instanceof Map<?, ?> m) {
            Integer value = m.get("value") instanceof Number n ? n.intValue() : null;
            Assert.notNull(value, "clear_tool_uses.trigger.value must not be null");
            b.trigger(ToolUsesTrigger.builder().type(ToolUsesTrigger.TypeEnum.TOOL_USES).value(value).build());
        } else if (edit.getKeep() instanceof Map<?, ?> m) {
            Integer value = m.get("value") instanceof Number n ? n.intValue() : null;
            if (value != null) {
                b.keep(ToolUsesKeep.builder().type(ToolUsesKeep.TypeEnum.TOOL_USES).value(value).build());
            }
        }
        if (edit.getExcludeTools() != null) {
            b.excludeTools(edit.getExcludeTools());
        }
        if (edit.getClearToolInputs() != null) {
            b.clearToolInputs(edit.getClearToolInputs()
                    ? ClearToolUsesInputs.builder().clearAll(true).build()
                    : ClearToolUsesInputs.builder().clearAll(false).build());
        }
        return b.build();
    }

    /**
     * tool_choice：字符串 auto / none / required → {@link ToolChoiceOptions}；
     * 对象 {@code {"type":"function","name":"..."}} → {@link ToolChoiceFunction}。
     */
    private static ToolChoice toSdkToolChoice(Object choice) {
        if (choice instanceof String s) {
            ToolChoiceOptions option = switch (s) {
                case "auto" -> ToolChoiceOptions.AUTO;
                case "none" -> ToolChoiceOptions.NONE;
                case "required" -> ToolChoiceOptions.REQUIRED;
                default -> throw new IllegalArgumentException(
                        "tool_choice must be auto / none / required or {\"type\":\"function\",\"name\":\"...\"} but was " + s);
            };
            return ToolChoice.ofToolChoiceOptions(option);
        }
        if (choice instanceof Map<?, ?> m) {
            Object type = m.get("type");
            if (!"function".equals(type)) {
                throw new IllegalArgumentException("tool_choice object type only supports 'function' but was " + type);
            }
            Object name = m.get("name");
            Assert.isInstanceOf(String.class, name, "tool_choice.function.name must be a string");
            Assert.hasText((String) name, "tool_choice.function.name must not be blank");
            return ToolChoice.ofTypedToolChoice(ToolChoiceFunction.builder()
                    .type(TypedToolChoiceType.FUNCTION).name((String) name).build());
        }
        throw new IllegalArgumentException("tool_choice must be a string or an object but was " + choice);
    }

    // =====================================================================================
    // 响应提炼
    // =====================================================================================

    static ArkResponseResult toResult(Response response) {
        Assert.notNull(response, "response must not be null");
        ArkResponseResult result = new ArkResponseResult();
        result.setId(response.getId());
        result.setModel(response.getModel());
        result.setStatus(statusValue(response.getStatus()));
        result.setCreatedAt(response.getCreatedAt());
        result.setPreviousResponseId(response.getPreviousResponseId());
        result.setExpireAt(response.getExpireAt());
        ResponseError responseError = response.getError();
        if (responseError != null) {
            ArkResponseResult.ResponseError error = new ArkResponseResult.ResponseError();
            error.setCode(responseError.getCode());
            error.setMessage(responseError.getMessage());
            result.setError(error);
        }
        IncompleteDetails incompleteDetails = response.getIncompleteDetails();
        if (incompleteDetails != null) {
            ArkResponseResult.IncompleteDetails details = new ArkResponseResult.IncompleteDetails();
            details.setReason(incompleteDetails.getReason());
            result.setIncompleteDetails(details);
        }

        StringBuilder text = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        List<FunctionCall> calls = new ArrayList<>();
        List<ArkResponseResult.OutputItem> outputItems = new ArrayList<>();
        String encrypted = null;

        List<OutputItem> output = response.getOutput();
        if (output != null) {
            for (OutputItem item : output) {
                if (item == null) {
                    continue;
                }
                // 内置工具调用记录（web_search_call / knowledge_search_call / image_process_call / mcp_call /
                // mcp_approval_request 等）：保留原始 JSON，供 tool 子包细化
                if (item.getType() != null && item.getType() != ItemType.MESSAGE && item.getType() != ItemType.REASONING) {
                    outputItems.add(toOutputItem(item));
                }
                if (item instanceof ItemOutputMessage message) {
                    List<OutputContentItem> parts = message.getContent();
                    if (parts != null) {
                        for (OutputContentItem part : parts) {
                            String partText = part instanceof OutputContentItemText t ? t.getText()
                                    : part instanceof OutputContentItemReasoningText r ? r.getText() : null;
                            if (StringUtils.hasLength(partText)) {
                                if (part instanceof OutputContentItemReasoningText) {
                                    reasoning.append(partText);
                                } else {
                                    text.append(partText);
                                }
                            }
                        }
                    }
                } else if (item instanceof ItemReasoning r) {
                    String rEncrypted = r.getEncryptedContent();
                    if (rEncrypted != null) {
                        encrypted = rEncrypted;
                    }
                    List<ReasoningSummaryPart> summary = r.getSummary();
                    if (summary != null) {
                        for (ReasoningSummaryPart part : summary) {
                            if (part != null && StringUtils.hasLength(part.getText())) {
                                reasoning.append(part.getText());
                            }
                        }
                    }
                    // 兼容 content[] 形式的 reasoning_text
                    List<OutputContentItem> rParts = r.getContent();
                    if (rParts != null) {
                        for (OutputContentItem part : rParts) {
                            if (part instanceof OutputContentItemReasoningText rt && StringUtils.hasLength(rt.getText())) {
                                reasoning.append(rt.getText());
                            }
                        }
                    }
                } else if (item instanceof ItemFunctionToolCall call) {
                    FunctionCall fc = new FunctionCall();
                    fc.setId(call.getId());
                    fc.setCallId(call.getCallId());
                    fc.setName(call.getName());
                    fc.setArguments(call.getArguments());
                    calls.add(fc);
                }
            }
        }
        result.setText(text.toString());
        if (!reasoning.isEmpty()) {
            result.setReasoningSummary(reasoning.toString());
        }
        if (!calls.isEmpty()) {
            result.setFunctionCalls(calls);
        }
        if (!outputItems.isEmpty()) {
            result.setOutputItems(outputItems);
        }
        result.setEncryptedContent(encrypted);
        result.setUsage(toUsage(response.getUsage()));
        return result;
    }

    /** 将 SDK 输出项转为摘要：type / id / status + 原始 JSON（经 SDK mapper 序列化，snake_case）。 */
    private static ArkResponseResult.OutputItem toOutputItem(com.volcengine.ark.runtime.models.responses.OutputItem item) {
        ArkResponseResult.OutputItem summary = new ArkResponseResult.OutputItem();
        summary.setType(item.getType() != null ? item.getType().getValue() : null);
        summary.setId(itemId(item));
        summary.setStatus(itemStatus(item));
        try {
            Object raw = ArkServiceFactory.responsesObjectMapper()
                    .readValue(ArkServiceFactory.responsesObjectMapper().writeValueAsString(item), Object.class);
            summary.setData(raw);
        } catch (Exception e) {
            log.debug("Failed to serialize output item {}", summary.getType(), e);
        }
        return summary;
    }

    private static String itemId(com.volcengine.ark.runtime.models.responses.OutputItem item) {
        if (item instanceof ItemFunctionToolCall i) return i.getId();
        if (item instanceof ItemFunctionWebSearch i) return i.getId();
        if (item instanceof ItemFunctionKnowledgeSearch i) return i.getId();
        if (item instanceof ItemFunctionImageProcess i) return i.getId();
        if (item instanceof ItemFunctionMcpCall i) return i.getId();
        if (item instanceof ItemFunctionMcpApprovalRequest i) return i.getId();
        if (item instanceof ItemDoubaoAppCall i) return i.getId();
        if (item instanceof ItemFunctionMcpListTools i) return i.getId();
        return null;
    }

    private static String statusValue(ResponseStatus status) {
        return status != null ? status.getValue() : null;
    }

    private static String itemStatus(com.volcengine.ark.runtime.models.responses.OutputItem item) {
        ItemStatus status = null;
        if (item instanceof ItemFunctionToolCall i) status = i.getStatus();
        else if (item instanceof ItemFunctionWebSearch i) status = i.getStatus();
        else if (item instanceof ItemFunctionKnowledgeSearch i) status = i.getStatus();
        else if (item instanceof ItemFunctionImageProcess i) status = i.getStatus();
        else if (item instanceof ItemDoubaoAppCall i) status = i.getStatus();
        return status != null ? status.getValue() : null;
    }

    private static ArkResponseResult.Usage toUsage(ResponseUsage usage) {
        if (usage == null) {
            return null;
        }
        ArkResponseResult.Usage u = new ArkResponseResult.Usage();
        u.setInputTokens(usage.getInputTokens());
        u.setOutputTokens(usage.getOutputTokens());
        u.setTotalTokens(usage.getTotalTokens());
        if (usage.getInputTokensDetails() != null) {
            u.setCachedTokens(usage.getInputTokensDetails().getCachedTokens());
        }
        if (usage.getOutputTokensDetails() != null) {
            u.setReasoningTokens(usage.getOutputTokensDetails().getReasoningTokens());
        }
        return u;
    }

    // =====================================================================================
    // 校验
    // =====================================================================================

    static void validate(ArkResponseRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
        boolean hasInput = StringUtils.hasText(request.getInput())
                || (request.getInputItems() != null && !request.getInputItems().isEmpty());
        Assert.isTrue(hasInput || StringUtils.hasText(request.getPreviousResponseId()),
                "input or input_items is required");

        if (request.getInputItems() != null) {
            for (int i = 0; i < request.getInputItems().size(); i++) {
                InputItem item = request.getInputItems().get(i);
                Assert.notNull(item, "input_items[" + i + "] must not be null");
                boolean isToolOutput = "function_call_output".equals(item.getType())
                        || "mcp_approval_response".equals(item.getType());
                if (isToolOutput) {
                    Assert.hasText(item.getCallId(), "input_items[" + i + "].call_id must not be blank");
                } else {
                    Assert.hasText(item.getRole(), "input_items[" + i + "].role must not be blank");
                }
            }
        }
        if (request.getMaxOutputTokens() != null) {
            Assert.isTrue(request.getMaxOutputTokens() > 0, "max_output_tokens must be > 0");
        }
        if (request.getThinking() != null && StringUtils.hasText(request.getThinking().getType())) {
            Assert.isTrue(THINKING_TYPES.contains(request.getThinking().getType()),
                    "thinking.type must be one of " + THINKING_TYPES + " but was " + request.getThinking().getType());
        }
        if (request.getReasoning() != null && StringUtils.hasText(request.getReasoning().getEffort())) {
            Assert.isTrue(EFFORTS.contains(request.getReasoning().getEffort()),
                    "reasoning.effort must be one of " + EFFORTS + " but was " + request.getReasoning().getEffort());
            // 官方约束：thinking.type=disabled 时 reasoning.effort 仅支持 minimal
            boolean thinkingDisabled = request.getThinking() != null
                    && ArkResponseRequest.THINKING_DISABLED.equals(request.getThinking().getType());
            Assert.isTrue(!thinkingDisabled || ArkResponseRequest.EFFORT_MINIMAL.equals(request.getReasoning().getEffort()),
                    "reasoning.effort must be 'minimal' when thinking.type is 'disabled'");
        }
        if (request.getText() != null && request.getText().getFormat() != null) {
            TextFormat f = request.getText().getFormat();
            Assert.hasText(f.getType(), "text.format.type must not be blank");
            Assert.isTrue(FORMATS.contains(f.getType()),
                    "text.format.type must be one of " + FORMATS + " but was " + f.getType());
            if (ArkResponseRequest.FORMAT_JSON_SCHEMA.equals(f.getType())) {
                Assert.hasText(f.getName(), "text.format.name is required for json_schema");
                Assert.notNull(f.getSchema(), "text.format.schema is required for json_schema");
            }
        }
        if (request.getTools() != null) {
            for (int i = 0; i < request.getTools().size(); i++) {
                FunctionToolDef def = request.getTools().get(i);
                Assert.notNull(def, "tools[" + i + "] must not be null");
                Assert.hasText(def.getName(), "tools[" + i + "].name must not be blank");
            }
        }
        if (request.getMaxToolCalls() != null) {
            Assert.isTrue(request.getMaxToolCalls() >= 1 && request.getMaxToolCalls() <= 10,
                    "max_tool_calls must be between 1 and 10");
        }
        if (request.getContextManagement() != null && request.getContextManagement().getEdits() != null) {
            List<ContextEdit> edits = request.getContextManagement().getEdits();
            for (int i = 0; i < edits.size(); i++) {
                ContextEdit edit = edits.get(i);
                Assert.notNull(edit, "context_management.edits[" + i + "] must not be null");
                Assert.isTrue(EDIT_TYPES.contains(edit.getType()),
                        "context edit type must be one of " + EDIT_TYPES + " but was " + edit.getType());
            }
            // 官方约束：组合使用时 clear_thinking 必须排在 clear_tool_uses 之前
            int clearThinkingIdx = -1;
            int clearToolUsesIdx = -1;
            for (int i = 0; i < edits.size(); i++) {
                if (ArkResponseRequest.EDIT_CLEAR_THINKING.equals(edits.get(i).getType())) {
                    clearThinkingIdx = i;
                }
                if (ArkResponseRequest.EDIT_CLEAR_TOOL_USES.equals(edits.get(i).getType())) {
                    clearToolUsesIdx = i;
                }
            }
            Assert.isTrue(clearThinkingIdx < 0 || clearToolUsesIdx < 0 || clearThinkingIdx < clearToolUsesIdx,
                    "context_management.edits: clear_thinking must come before clear_tool_uses");
        }
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Volcengine api key is not configured");
        }
    }
}
