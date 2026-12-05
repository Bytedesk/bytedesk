package com.bytedesk.ai.provider.zhipuai.zrag;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 问答 Agent 流式对话接口（基址 {@code /api/zrag}）
 * https://docs.bigmodel.cn/api-reference/agent-api/问答-agent-对话（流式）
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/zrag")
@RequiredArgsConstructor
public class ZhipuaiZragRestController {

    private final ZhipuaiZragService zragService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 问答 Agent 流式对话
     * POST http://127.0.0.1:9003/zhipuai/zrag/chat
     *
     * <p>
     * 固定返回 {@code text/event-stream}，每条 SSE data 为智谱原始事件 JSON（透传）；
     * 终止事件为 {@code done} / {@code error}。续聊时客户端传 Header {@code X-Session-Id}
     * （首次对话省略）；若上游返回会话 ID，则通过同名响应头透传给客户端。
     * </p>
     */
    @Operation(summary = "Zhipuai Zrag Chat", description = "Stream a Q&A agent chat via Zhipuai zrag API (SSE)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "zhipuai zrag chat")
    @PostMapping("/chat")
    public Object chat(
            @RequestBody ZhipuaiZragChatRequest request,
            @RequestHeader(value = ZhipuaiZragService.SESSION_HEADER, required = false) String sessionId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai zrag service is not available", 500, null));
        }
        if (!zragService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            ZhipuaiZragService.EmitterResult result = zragService.chatStreamToEmitter(request, sessionId, 0L);
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM);
            if (StringUtils.hasText(result.sessionId())) {
                builder.header(ZhipuaiZragService.SESSION_HEADER, result.sessionId());
            }
            return builder.body(result.emitter());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai zrag request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai zrag", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
