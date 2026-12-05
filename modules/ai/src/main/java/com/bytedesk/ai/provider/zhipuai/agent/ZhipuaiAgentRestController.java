package com.bytedesk.ai.provider.zhipuai.agent;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
 * 智谱 智能体 API（内嵌智能体，区别于 {@code managedagent} 包的 Managed Agents）
 * https://docs.bigmodel.cn/api-reference/agent-api/智能体对话
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/agent")
@RequiredArgsConstructor
public class ZhipuaiAgentRestController {

    private final ZhipuaiAgentService agentService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 智能体对话
     * POST http://127.0.0.1:9003/zhipuai/agent/chat
     *
     * <p>
     * {@code stream=false}（默认）时同步返回 {@code JsonResult<ZhipuaiAgentChatResponse>}；
     * {@code stream=true} 时返回 {@code text/event-stream}，每条 SSE data 为智谱原始分片 JSON。
     * </p>
     */
    @Operation(summary = "Zhipuai Agent Chat", description = "Chat with an embedded Zhipuai agent (JSON or SSE when stream=true)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "zhipuai agent chat")
    @PostMapping("/chat")
    public Object chat(@RequestBody ZhipuaiAgentChatRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai agent service is not available", 500, null));
        }
        if (!agentService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        boolean streaming = request != null && Boolean.TRUE.equals(request.stream());
        try {
            if (streaming) {
                return agentService.chatStreamToEmitter(request, 0L);
            }
            return ResponseEntity.ok(JsonResult.success(agentService.chat(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai agent request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai agent", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 查询对话历史（官方当前仅支持 slides_glm_agent）
     * POST http://127.0.0.1:9003/zhipuai/agent/conversation
     */
    @Operation(summary = "Zhipuai Agent Conversation History", description = "Query Zhipuai agent conversation history")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai agent conversation")
    @PostMapping("/conversation")
    public ResponseEntity<JsonResult<ZhipuaiAgentHistoryResponse>> conversation(@RequestBody ZhipuaiAgentHistoryRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai agent service is not available", 500, null));
        }
        if (!agentService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(agentService.history(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai agent conversation request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error querying zhipuai agent conversation", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 查询异步任务结果（status: success / failed / pending）
     * POST http://127.0.0.1:9003/zhipuai/agent/async-result
     */
    @Operation(summary = "Zhipuai Agent Async Result", description = "Query a Zhipuai agent async task result")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai agent async result")
    @PostMapping("/async-result")
    public ResponseEntity<JsonResult<ZhipuaiAgentAsyncResultResponse>> asyncResult(
            @RequestBody ZhipuaiAgentAsyncResultRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai agent service is not available", 500, null));
        }
        if (!agentService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(agentService.asyncResult(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai agent async-result request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error querying zhipuai agent async result", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
