/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 12:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.openai;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.openai.core.JsonField;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCompletedEvent;
import com.openai.models.responses.ResponseIncompleteEvent;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputMessage;
import com.openai.models.responses.ResponseOutputItemDoneEvent;
import com.openai.models.responses.ResponseOutputText;
import com.openai.models.responses.ResponseStreamEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * Responses 终态事件的 {@code output_text.annotations} 补齐。
 *
 * <p>
 * OpenAI 官方规范把 {@code ResponseOutputText.annotations} 定义为<b>必填</b>属性，官方 Java SDK 据此生成
 * 会抛异常的 {@code annotations()} 访问器；Spring AI 2.1.0 的 {@code ResponsesItemMapper.reportedValues}
 * 在处理终态（{@code response.completed} / {@code response.incomplete} 以及同步 {@code create}）时无条件调用它。
 * 火山方舟等 OpenAI 兼容端点的 {@code output_text} 内容<b>省略</b>了 {@code annotations} 字段，
 * 导致每段增量都正常送达、但终态 chunk 抛出
 * {@code OpenAIInvalidDataException: `annotations` is not set}：用量、finishReason 全部丢失。
 * </p>
 *
 * <p>
 * 本类只用 SDK 公开 API（{@code toBuilder()} / {@code ofMessage()} / {@code ofOutputText()}）重建终态事件，
 * 把缺失的 {@code annotations} 补为空列表；其他字段（refusal、reasoning、function_call、usage 等）原样保留。
 * 仅在<b>确实缺失</b>时才重建，官方端点正常返回 {@code annotations: []} 的事件对象引用不变。
 * </p>
 *
 * @author bytedesk.com
 */
@Slf4j
final class ResponsesOutputNormalizer {

    private ResponsesOutputNormalizer() {
    }

    /** SDK 对缺失的必填 {@code annotations} 字段持有的 {@code JsonField} 形态（missing）。 */
    private static final String LOG_PREFIX = "[responses-output-normalizer]";

    /**
     * 规范化流式事件：{@code output_item.done} 与终态事件补齐 {@code annotations}，其余事件原样返回。
     *
     * <p>
     * 两处都要补：Spring AI 2.1.0 的 {@code ResponsesStreamAssembler} 把 {@code output_item.done} 的
     * {@code item} 累积到 {@code outputItems}，终态 {@code terminalChunk} <b>优先</b>用这份累积列表，
     * 仅当它为空时才读 {@code response.output()}。只补终态事件而不补 {@code output_item.done}，
     * 异常依旧（2026-12-05 第一次修复即漏在此处）。
     * </p>
     */
    static ResponseStreamEvent normalizeEvent(ResponseStreamEvent event) {
        if (event == null) {
            return null;
        }
        try {
            if (event.isOutputItemDone()) {
                ResponseOutputItemDoneEvent done = event.asOutputItemDone();
                return ResponseStreamEvent.ofOutputItemDone(
                        done.toBuilder().item(normalizeItem(done.item())).build());
            }
            if (event.isCompleted()) {
                ResponseCompletedEvent completed = event.asCompleted();
                return ResponseStreamEvent.ofCompleted(
                        completed.toBuilder().response(normalizeResponse(completed.response())).build());
            }
            if (event.isIncomplete()) {
                ResponseIncompleteEvent incomplete = event.asIncomplete();
                return ResponseStreamEvent.ofIncomplete(
                        incomplete.toBuilder().response(normalizeResponse(incomplete.response())).build());
            }
        } catch (Exception e) {
            // 补齐失败不能吞掉事件：按原事件交给 Spring AI，由上游明确报错
            log.warn("{} Failed to normalize terminal Responses event; passing it through unchanged", LOG_PREFIX, e);
        }
        return event;
    }

    /**
     * 规范化同步 {@code Response}：补齐 {@code output_text.annotations}。
     */
    static Response normalizeResponse(Response response) {
        if (response == null || !needsNormalization(response)) {
            return response;
        }
        List<ResponseOutputItem> output = response.output();
        List<ResponseOutputItem> normalized = new ArrayList<>(output.size());
        for (ResponseOutputItem item : output) {
            normalized.add(normalizeItem(item));
        }
        return response.toBuilder().output(normalized).build();
    }

    /** 只有存在缺失 {@code annotations} 的 {@code output_text} 时才需要重建。 */
    private static boolean needsNormalization(Response response) {
        for (ResponseOutputItem item : safeOutput(response)) {
            Optional<ResponseOutputMessage> message = item.message();
            if (message.isEmpty()) {
                continue;
            }
            for (ResponseOutputMessage.Content content : message.get().content()) {
                Optional<ResponseOutputText> outputText = content.outputText();
                if (outputText.isPresent() && isMissingAnnotations(outputText.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ResponseOutputItem> safeOutput(Response response) {
        try {
            return response.output();
        } catch (Exception e) {
            return List.of();
        }
    }

    private static boolean isMissingAnnotations(ResponseOutputText outputText) {
        JsonField<List<ResponseOutputText.Annotation>> field = outputText._annotations();
        return field.isMissing() || field.isNull();
    }

    private static ResponseOutputItem normalizeItem(ResponseOutputItem item) {
        Optional<ResponseOutputMessage> message = item.message();
        if (message.isEmpty()) {
            return item;
        }
        ResponseOutputMessage original = message.get();
        List<ResponseOutputMessage.Content> contents = original.content();
        List<ResponseOutputMessage.Content> normalizedContents = new ArrayList<>(contents.size());
        boolean changed = false;
        for (ResponseOutputMessage.Content content : contents) {
            Optional<ResponseOutputText> outputText = content.outputText();
            if (outputText.isPresent() && isMissingAnnotations(outputText.get())) {
                normalizedContents.add(ResponseOutputMessage.Content.ofOutputText(
                        outputText.get().toBuilder().annotations(List.of()).build()));
                changed = true;
            } else {
                normalizedContents.add(content);
            }
        }
        if (!changed) {
            return item;
        }
        return ResponseOutputItem.ofMessage(original.toBuilder().content(normalizedContents).build());
    }
}
