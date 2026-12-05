/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.adminAccess;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTaskResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeImageTranslationRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeImageTranslationService;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationOptions;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E7 / E9：DashScope 文本翻译（同步 + SSE）、图像翻译（同步拒绝旧模型 / 异步任务 / 任务查询门禁）。
 */
class DashscopeTranslationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), server.url("/api/v1").toString(), "");
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    // ────────────────────────────── E7 文本翻译 ──────────────────────────────

    @Test
    void translateSendsSingleUserMessageAndNestedTranslationOptions() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"choices":[{"index":0,"finish_reason":"stop","message":{"role":"assistant",
                          "content":"I didn't laugh after watching this video."}}],
                          "usage":{"input_tokens":53,"output_tokens":9,"total_tokens":62}},
                         "request_id":"req-t"}
                        """).build());
        DashscopeTranslationRequest request = textRequest("qwen-mt-plus", "我看到这个视频后没有笑", false);
        request.getTranslationOptions().setTerms(List.of(Map.of("source", "视频", "target", "video")));

        DashscopeTranslationResponse response = new DashscopeTranslationService(support).translate(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/aigc/text-generation/generation", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        JsonNode messages = body.path("input").path("messages");
        assertEquals(1, messages.size());
        assertEquals("user", messages.get(0).path("role").asText());
        assertEquals("我看到这个视频后没有笑", messages.get(0).path("content").asText());
        JsonNode options = body.path("parameters").path("translation_options");
        assertEquals("auto", options.path("source_lang").asText());
        assertEquals("English", options.path("target_lang").asText());
        assertEquals("video", options.path("terms").get(0).path("target").asText());
        assertTrue(body.path("parameters").path("stream").isMissingNode());

        assertEquals("I didn't laugh after watching this video.", response.getContent());
        assertEquals("stop", response.getFinishReason());
        assertEquals(62, response.getUsage().get("total_tokens"));
        assertEquals("req-t", response.getRequestId());
    }

    @Test
    void translateStreamSendsSseHeaderAndForwardsChunksUntilEof() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body("""
                        data:{"output":{"choices":[{"message":{"content":"I"}}],"status":"in_progress"}}

                        data:{"output":{"choices":[{"message":{"content":"I didn't"}}],"status":"in_progress"}}

                        data:{"output":{"choices":[{"message":{"content":"I didn't laugh."}}],"status":"finished","finish_reason":"stop"}}

                        """)
                .build());
        DashscopeTranslationRequest request = textRequest("qwen-mt-flash", "我没有笑", true);
        request.setIncrementalOutput(true);

        java.util.List<String> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        AliyunSseSupport.StreamHandle handle = new DashscopeTranslationService(support).translateStream(request, events::add);
        assertTrue(handle.awaitConnected(java.time.Duration.ofSeconds(10)));
        assertNull(handle.upstreamError());

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-SSE"));
        assertEquals("text/event-stream", recorded.getHeaders().get("Accept"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertTrue(body.path("parameters").path("stream").asBoolean());
        assertTrue(body.path("parameters").path("incremental_output").asBoolean());

        assertTrue(handle.awaitFinished(java.time.Duration.ofSeconds(10)), "stream should finish at upstream EOF");
        assertTrue(handle.isCompletedNormally());
        assertEquals(3, events.size(), () -> "expected 3 forwarded data events but got " + events);
        assertTrue(events.get(2).contains("I didn't laugh."));
        assertFalse(events.stream().anyMatch(e -> e.contains("[DONE]")), "DashScope native has no [DONE] sentinel");
        handle.close();
    }

    @Test
    void translateStreamSurfacesUpstreamRejectionBeforeFirstByte() {
        server.enqueue(new MockResponse.Builder().code(400).addHeader("Content-Type", "application/json")
                .body("""
                        {"code":"InvalidParameter","message":"target_lang invalid","request_id":"req-e"}
                        """).build());
        DashscopeTranslationRequest request = textRequest("qwen-mt-plus", "hi", true);

        AliyunSseSupport.StreamHandle handle = new DashscopeTranslationService(support).translateStream(request);
        assertFalse(AliyunSseSupport.awaitConnected(handle));
        assertTrue(handle.upstreamError() instanceof AliyunSseSupport.UpstreamStatusException);
        AliyunSseSupport.UpstreamStatusException error = (AliyunSseSupport.UpstreamStatusException) handle.upstreamError();
        assertEquals(400, error.status().value());
        assertTrue(error.body().contains("req-e"));
        handle.close();
    }

    @Test
    void translateRejectsMissingTargetLangBeforeUpstream() {
        DashscopeTranslationRequest request = textRequest("qwen-mt-plus", "hi", false);
        request.getTranslationOptions().setTargetLang(null);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeTranslationService(support).translate(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── E9 图像翻译 ──────────────────────────────

    @Test
    void imageTranslateSyncReturnsImageUrlWithoutAsyncHeader() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"image_url":"https://dashscope-result-sh.oss-cn-beijing.aliyuncs.com/1.png"},
                         "usage":{"image_count":1},"request_id":"req-i"}
                        """).build());
        DashscopeImageTranslationRequest request = imageRequest("qwen-mt-image-2.0", false);

        String url = new DashscopeImageTranslationService(support, adminAccess(support)).translateSync(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/aigc/image2image/image-synthesis", recorded.getUrl().encodedPath());
        assertNull(recorded.getHeaders().get("X-DashScope-Async"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("https://img.example.com/a.webp", body.path("input").path("image_url").asText());
        assertEquals("zh", body.path("input").path("source_lang").asText());
        assertFalse(body.path("input").path("ext").path("config").path("imageSegment").asBoolean());
        assertEquals("https://dashscope-result-sh.oss-cn-beijing.aliyuncs.com/1.png", url);
    }

    @Test
    void imageTranslateSyncRejectsAsyncOnlyModelInsteadOfSwitchingMode() {
        DashscopeImageTranslationRequest request = imageRequest(DashscopeImageTranslationRequest.ASYNC_ONLY_MODEL, false);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeImageTranslationService(support, adminAccess(support)).translateSync(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertTrue(ex.getMessage().contains("only supports async"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void imageTranslateAsyncSendsAsyncHeaderAndParsesTask() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"task_id":"img-task-1","task_status":"PENDING"},"request_id":"req-a"}
                        """).build());
        DashscopeImageTranslationRequest request = imageRequest("qwen-mt-image", true);

        DashscopeTaskResponse task = new DashscopeImageTranslationService(support, adminAccess(support))
                .translateAsync(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-Async"));
        assertEquals("img-task-1", task.getTaskId());
        assertEquals("PENDING", task.getTaskStatus());
    }

    @Test
    void imageTaskQueryRequiresAdmin() {
        DashscopeImageTranslationService nonAdmin = new DashscopeImageTranslationService(support, adminAccess(support));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class, () -> nonAdmin.getTask("img-task-1", null));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN, ex.getKind());
        assertEquals(0, server.getRequestCount());

        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"task_id":"img-task-1","task_status":"SUCCEEDED",
                          "image_url":"https://r/translated.png"},"request_id":"req-q"}
                        """).build());
        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true),
                server.url("/api/v1").toString(), "");
        DashscopeTaskResponse task = new DashscopeImageTranslationService(adminSupport, adminAccess(adminSupport))
                .getTask("img-task-1", null);
        assertEquals("SUCCEEDED", task.getTaskStatus());
        assertEquals("https://r/translated.png", task.getImageUrl());
    }

    @Test
    void imageTranslateSyncWithoutImageUrlBecomesUpstreamServerError() {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{},"request_id":"req-x"}
                        """).build());
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeImageTranslationService(support, adminAccess(support))
                        .translateSync(imageRequest("qwen-mt-image-2.0", false)));
        assertEquals(AliyunProviderException.Kind.UPSTREAM_SERVER, ex.getKind());
        assertEquals("req-x", ex.getRequestId());
    }

    // ────────────────────────────── fixtures ──────────────────────────────

    private static DashscopeTranslationRequest textRequest(String model, String text, boolean stream) {
        DashscopeTranslationRequest request = new DashscopeTranslationRequest();
        request.setModel(model);
        request.setText(text);
        request.setStream(stream);
        DashscopeTranslationOptions options = new DashscopeTranslationOptions();
        options.setSourceLang("auto");
        options.setTargetLang("English");
        request.setTranslationOptions(options);
        return request;
    }

    private static DashscopeImageTranslationRequest imageRequest(String model, boolean async) {
        DashscopeImageTranslationRequest request = new DashscopeImageTranslationRequest();
        request.setModel(model);
        request.setImageUrl("https://img.example.com/a.webp");
        request.setSourceLang("zh");
        request.setTargetLang("en");
        request.setAsync(async);
        request.setImageSegment(false);
        return request;
    }
}
