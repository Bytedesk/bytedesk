package com.bytedesk.ai.provider.volcengine.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.sun.net.httpserver.HttpServer;
import com.volcengine.ark.runtime.models.responses.ListInputItemsResponse;

/**
 * Responses API 流式事件与输入项列表回归测试（走真实本地 HTTP，覆盖 SDK SSE 解析全链路）。
 *
 * <p>对应文档：response-lifecycle / streaming-responses-tools / audio-and-errors / get-response-context-api。</p>
 */
class ArkResponseServiceStreamTest {

    private HttpServer server;

    /** 测试服务端收到的 query string，用于断言分页参数透传。 */
    private volatile String capturedQuery;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldDispatchLifecycleToolTranscriptionAndFunctionCallEvents() {
        String sse = sse(
                event("response.created", "{\"type\":\"response.created\",\"sequence_number\":0,"
                        + "\"response\":{\"id\":\"resp_1\",\"object\":\"response\",\"model\":\"doubao-seed-2-1-pro-260915\","
                        + "\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.in_progress", "{\"type\":\"response.in_progress\",\"sequence_number\":1,"
                        + "\"response\":{\"id\":\"resp_1\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.output_text.delta", "{\"type\":\"response.output_text.delta\",\"sequence_number\":2,"
                        + "\"item_id\":\"msg_1\",\"output_index\":0,\"content_index\":0,\"delta\":\"你好\"}"),
                event("response.function_call_arguments.delta", "{\"type\":\"response.function_call_arguments.delta\","
                        + "\"sequence_number\":3,\"item_id\":\"fc_1\",\"output_index\":1,\"delta\":\"{\\\"city\\\":\"}"),
                event("response.web_search_call.searching", "{\"type\":\"response.web_search_call.searching\","
                        + "\"sequence_number\":4,\"item_id\":\"ws_1\",\"output_index\":2}"),
                event("response.transcription_text.delta", "{\"type\":\"response.transcription_text.delta\","
                        + "\"sequence_number\":5,\"item_id\":\"msg_2\",\"output_index\":3,\"transcription_index\":0,"
                        + "\"start_time\":0,\"end_time\":120,\"delta\":\"转写\"}"),
                event("response.completed", "{\"type\":\"response.completed\",\"sequence_number\":6,"
                        + "\"response\":{\"id\":\"resp_1\",\"object\":\"response\",\"model\":\"doubao-seed-2-1-pro-260915\","
                        + "\"status\":\"completed\",\"created_at\":1730000000,\"previous_response_id\":\"resp_0\","
                        + "\"output\":[{\"type\":\"message\",\"id\":\"msg_1\",\"role\":\"assistant\",\"status\":\"completed\","
                        + "\"content\":[{\"type\":\"output_text\",\"text\":\"你好，世界\"}]}],"
                        + "\"usage\":{\"input_tokens\":10,\"output_tokens\":5,\"total_tokens\":15}}}"));

        serve(sse, "/api/v3/responses", MediaType.TEXT_EVENT_STREAM_VALUE);

        List<String> texts = new ArrayList<>();
        List<String> reasoning = new ArrayList<>();
        List<String[]> functionArgs = new ArrayList<>();
        List<String[]> transcriptions = new ArrayList<>();
        List<ArkResponseStreamEvent> events = new ArrayList<>();
        ArkResponseResult[] completed = {null};

        ArkResponseResult result = service().createStream(
                ArkResponseRequest.builder().input("hi").build(),
                new ArkResponseService.StreamListener() {
                    @Override
                    public void onText(String delta) {
                        texts.add(delta);
                    }

                    @Override
                    public void onReasoning(String delta) {
                        reasoning.add(delta);
                    }

                    @Override
                    public void onFunctionCallArguments(String itemId, Long outputIndex, String delta) {
                        functionArgs.add(new String[] {itemId, String.valueOf(outputIndex), delta});
                    }

                    @Override
                    public void onTranscription(String delta, Long transcriptionIndex, Long startTime,
                            Long endTime) {
                        transcriptions.add(new String[] {delta, String.valueOf(transcriptionIndex),
                                String.valueOf(startTime), String.valueOf(endTime)});
                    }

                    @Override
                    public void onEvent(ArkResponseStreamEvent event) {
                        events.add(event);
                    }

                    @Override
                    public void onComplete(ArkResponseResult r) {
                        completed[0] = r;
                    }
                });

        // 已分类事件
        assertEquals(List.of("你好"), texts);
        assertTrue(reasoning.isEmpty());
        assertEquals(1, functionArgs.size());
        assertEquals("fc_1", functionArgs.get(0)[0]);
        assertEquals("1", functionArgs.get(0)[1]);
        assertEquals("{\"city\":", functionArgs.get(0)[2]);
        assertEquals(1, transcriptions.size());
        assertEquals("转写", transcriptions.get(0)[0]);
        assertEquals("0", transcriptions.get(0)[1]);
        assertEquals("0", transcriptions.get(0)[2]);
        assertEquals("120", transcriptions.get(0)[3]);

        // 每个事件均回调 onEvent，并按文档归类
        assertEquals(7, events.size());
        assertEquals("lifecycle", events.get(0).getCategory());
        assertEquals("response.created", events.get(0).getType());
        assertEquals(0L, events.get(0).getSequenceNumber());
        assertEquals("lifecycle", events.get(1).getCategory());
        assertEquals("text", events.get(2).getCategory());
        assertEquals("你好", events.get(2).getDelta());
        assertEquals("function_call", events.get(3).getCategory());
        assertEquals("fc_1", events.get(3).getItemId());
        assertEquals("tool", events.get(4).getCategory());
        assertEquals("transcription", events.get(5).getCategory());
        assertEquals(120L, events.get(5).getEndTime());
        assertEquals("lifecycle", events.get(6).getCategory());
        // raw 保留原始 JSON（snake_case）
        assertInstanceOf(Map.class, events.get(5).getRaw());
        assertEquals("转写", ((Map<?, ?>) events.get(5).getRaw()).get("delta"));

        // 最终结果：lifecycle 字段 + 文本 + usage
        assertNotNull(completed[0]);
        assertSame(completed[0], result);
        assertEquals("resp_1", result.getId());
        assertEquals("completed", result.getStatus());
        assertEquals(1730000000L, result.getCreatedAt());
        assertEquals("resp_0", result.getPreviousResponseId());
        assertEquals("你好，世界", result.getText());
        assertEquals(15L, result.getUsage().getTotalTokens());
        assertNull(result.getError());
        assertNull(result.getIncompleteDetails());
    }

    @Test
    void shouldExposeIncompleteAndFailedTerminalStates() throws IOException {
        serve(sse(event("response.incomplete", "{\"type\":\"response.incomplete\",\"sequence_number\":2,"
                + "\"response\":{\"id\":\"resp_2\",\"status\":\"incomplete\",\"output\":[],"
                + "\"incomplete_details\":{\"reason\":\"max_output_tokens\"},\"usage\":{\"input_tokens\":1,"
                + "\"output_tokens\":2,\"total_tokens\":3}}}")),
                "/api/v3/responses", MediaType.TEXT_EVENT_STREAM_VALUE);

        ArkResponseResult incomplete = service().createStream(ArkResponseRequest.builder().input("hi").build(),
                new ArkResponseService.StreamListener() {});

        assertEquals("incomplete", incomplete.getStatus());
        assertNotNull(incomplete.getIncompleteDetails());
        assertEquals("max_output_tokens", incomplete.getIncompleteDetails().getReason());

        server.stop(0);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serve(sse(event("response.failed", "{\"type\":\"response.failed\",\"sequence_number\":1,"
                + "\"response\":{\"id\":\"resp_3\",\"status\":\"failed\",\"output\":[],"
                + "\"error\":{\"code\":\"InvalidParameter\",\"message\":\"bad param\"}}}")),
                "/api/v3/responses", MediaType.TEXT_EVENT_STREAM_VALUE);

        ArkResponseResult failed = service().createStream(ArkResponseRequest.builder().input("hi").build(),
                new ArkResponseService.StreamListener() {});

        assertEquals("failed", failed.getStatus());
        assertNotNull(failed.getError());
        assertEquals("InvalidParameter", failed.getError().getCode());
        assertEquals("bad param", failed.getError().getMessage());
    }

    @Test
    void shouldSurfaceServerErrorEventViaOnError() {
        serve(sse(
                event("response.created", "{\"type\":\"response.created\",\"sequence_number\":0,"
                        + "\"response\":{\"id\":\"resp_4\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("error", "{\"type\":\"error\",\"sequence_number\":1,\"code\":\"ContextLengthExceeded\","
                        + "\"message\":\"too long\",\"param\":\"input\"}")),
                "/api/v3/responses", MediaType.TEXT_EVENT_STREAM_VALUE);

        List<ArkResponseStreamEvent> events = new ArrayList<>();
        Throwable[] errors = {null};
        ArkResponseResult[] results = {null};

        service().createStream(ArkResponseRequest.builder().input("hi").build(),
                new ArkResponseService.StreamListener() {
                    @Override
                    public void onEvent(ArkResponseStreamEvent event) {
                        events.add(event);
                    }

                    @Override
                    public void onError(Throwable error) {
                        errors[0] = error;
                    }

                    @Override
                    public void onComplete(ArkResponseResult result) {
                        results[0] = result;
                    }
                });

        ArkResponseService.ArkResponseException ex =
                assertInstanceOf(ArkResponseService.ArkResponseException.class, errors[0]);
        assertEquals("ContextLengthExceeded", ex.getCode());
        assertEquals("input", ex.getParam());
        assertTrue(ex.getMessage().contains("too long"));

        assertEquals(2, events.size());
        ArkResponseStreamEvent errorEvent = events.get(1);
        assertEquals("error", errorEvent.getCategory());
        assertEquals("ContextLengthExceeded", errorEvent.getCode());
        assertEquals("input", errorEvent.getParam());

        // 终止结果状态为 failed 且携带 error
        assertNotNull(results[0]);
        assertEquals("failed", results[0].getStatus());
        assertEquals("ContextLengthExceeded", results[0].getError().getCode());
    }

    @Test
    void shouldPassPagingParamsAndMapInputItemsPage() {
        serveJson("{\"object\":\"list\",\"data\":[{\"type\":\"message\",\"role\":\"user\","
                + "\"content\":\"hello\",\"id\":\"item_1\"},{\"type\":\"function_call_output\",\"call_id\":\"call_1\","
                + "\"output\":\"ok\",\"id\":\"item_2\"}],\"first_id\":\"item_1\",\"last_id\":\"item_2\",\"has_more\":true}",
                "/api/v3/responses/resp_1/input_items");

        ArkResponseInputItemsResult page = service().listInputItems(
                "resp_1", "cursor_a", null, 50, "asc", List.of("message.input_image.image_url"));

        assertTrue(capturedQuery.contains("after=cursor_a"));
        assertTrue(capturedQuery.contains("limit=50"));
        assertTrue(capturedQuery.contains("order=asc"));
        assertTrue(capturedQuery.contains("message.input_image.image_url"));
        assertEquals("resp_1", page.getResponseId());
        assertEquals("list", page.getObject());
        assertEquals("item_1", page.getFirstId());
        assertEquals("item_2", page.getLastId());
        assertTrue(page.getHasMore());
        assertEquals(2, page.getData().size());
        assertEquals("message", ((Map<?, ?>) page.getData().get(0)).get("type"));
        assertEquals("hello", ((Map<?, ?>) page.getData().get(0)).get("content"));
        assertEquals("function_call_output", ((Map<?, ?>) page.getData().get(1)).get("type"));
        assertEquals("call_1", ((Map<?, ?>) page.getData().get(1)).get("call_id"));
    }

    @Test
    void shouldRejectInvalidPagingParamsBeforeCallingUpstream() {
        ArkResponseService service = service();
        try {
            service.listInputItems("resp_1", null, null, 101, null, null);
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("limit"));
        }
        try {
            service.listInputItems("resp_1", null, null, null, "descx", null);
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("order"));
        }
        try {
            service.listInputItems("", null, null, null, null, null);
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("responseId"));
        }
    }

    @Test
    void shouldMapInputItemsPageWithoutData() {
        ListInputItemsResponse empty = new ListInputItemsResponse();
        empty.setHasMore(false);

        ArkResponseInputItemsResult result = ArkResponseService.toInputItemsResult("resp_x", empty);

        assertEquals("resp_x", result.getResponseId());
        assertEquals("list", result.getObject());
        assertFalse(result.getHasMore());
        assertNotNull(result.getData());
        assertTrue(result.getData().isEmpty());
        assertNull(result.getFirstId());
    }

    @Test
    void shouldCategorizeStreamEventTypes() {
        assertEquals("lifecycle", ArkResponseService.categoryOf("response.created"));
        assertEquals("lifecycle", ArkResponseService.categoryOf("response.output_item.added"));
        assertEquals("text", ArkResponseService.categoryOf("response.output_text.done"));
        assertEquals("reasoning", ArkResponseService.categoryOf("response.reasoning_summary_text.delta"));
        assertEquals("reasoning", ArkResponseService.categoryOf("response.reasoning_text.delta"));
        assertEquals("function_call", ArkResponseService.categoryOf("response.function_call_arguments.done"));
        assertEquals("transcription", ArkResponseService.categoryOf("response.transcription_part.added"));
        assertEquals("tool", ArkResponseService.categoryOf("response.mcp_call.completed"));
        assertEquals("tool", ArkResponseService.categoryOf("response.doubao_app_search.completed"));
        assertEquals("error", ArkResponseService.categoryOf("error"));
    }

    // =====================================================================================
    // 辅助
    // =====================================================================================

    private ArkResponseService service() {
        return new ArkResponseService(baseUrl(), "test-api-key");
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static String event(String type, String data) {
        return "event: " + type + "\ndata: " + data + "\n\n";
    }

    private static String sse(String... events) {
        return String.join("", events);
    }

    private void serve(String body, String path, String contentType) {
        server.createContext(path, exchange -> {
            capturedQuery = exchange.getRequestURI().getRawQuery();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    private void serveJson(String body, String path) {
        serve(body, path, MediaType.APPLICATION_JSON_VALUE);
    }
}
