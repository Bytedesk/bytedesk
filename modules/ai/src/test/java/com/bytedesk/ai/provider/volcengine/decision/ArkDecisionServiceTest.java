package com.bytedesk.ai.provider.volcengine.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

/**
 * 决策评估（System One API）回归测试（真实本地 HTTP：beta 头 + 请求形状 + 三类答案映射 + 校验）。
 */
class ArkDecisionServiceTest {

    private HttpServer server;

    private volatile String capturedPath;

    private volatile Map<String, String> capturedHeaders;

    private volatile String capturedBody;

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
    void shouldCallBetaEndpointWithHeaderAndMapAllAnswerTypes() {
        serve("{\"model\":\"doubao-seed-2-1-lite-260915\",\"answers\":{"
                + "\"refund\":{\"type\":\"noul\",\"noul\":0.96},"
                + "\"team\":{\"type\":\"choice\",\"choice\":\"质量\",\"confidence\":0.91,"
                + "\"probabilities\":{\"财务\":0.05,\"质量\":0.91,\"物流\":0.04}},"
                + "\"risk\":{\"type\":\"score\",\"score\":1.82,\"confidence\":0.88,"
                + "\"probabilities\":{\"0\":0.03,\"1\":0.12,\"2\":0.85},"
                + "\"legend\":{\"0\":\"低\",\"1\":\"中\",\"2\":\"高\"}}},"
                + "\"usage\":{\"input_tokens\":76,\"output_tokens\":0}}");

        ArkDecisionRequest request = ArkDecisionRequest.builder()
                .model("doubao-seed-2-1-lite-260915")
                .state("客户反馈：收到的杯子裂了，请退回货款。")
                .questions(new HashMap<>(Map.of(
                        "refund", ArkDecisionRequest.Question.noul("客户是否明确要求退款？", "明确退款", "未提退款"),
                        "team", ArkDecisionRequest.Question.choice("选择团队",
                                Map.of("财务", "扣款", "质量", "损坏", "物流", "延迟")),
                        "risk", ArkDecisionRequest.Question.score("风险等级",
                                List.of("低", "中", "高")))))
                .build();

        ArkDecisionResult result = service().evaluate(request);

        assertEquals("/api/v1/systemone", capturedPath);
        assertEquals("true", header("ark-beta-systemone-api"));
        assertEquals("Bearer test-api-key", header("Authorization"));
        assertTrue(capturedBody.contains("\"type\":\"noul\""));
        assertTrue(capturedBody.contains("\"type\":\"choice\""));
        assertTrue(capturedBody.contains("\"type\":\"score\""));
        assertTrue(capturedBody.contains("\"criteria\":[\"低\",\"中\",\"高\"]"));

        assertEquals(0.96, result.noulOf("refund"));
        assertEquals("质量", result.choiceOf("team"));
        assertEquals(0.91, result.answer("team").getConfidence());
        assertEquals(1.82, result.scoreOf("risk"));
        assertEquals("高", result.answer("risk").getLegend().get("2"));
        assertEquals(76L, result.getUsage().getInputTokens());
    }

    @Test
    void shouldSendMultimodalStateParts() {
        serve("{\"model\":\"m\",\"answers\":{\"q\":{\"type\":\"noul\",\"noul\":0.5}},\"usage\":{}}");

        ArkDecisionRequest request = ArkDecisionRequest.builder().model("m")
                .state(List.of(
                        ArkDecisionRequest.StatePart.ofText("这张图是什么"),
                        ArkDecisionRequest.StatePart.ofImageUrl("https://x/a.png")))
                .questions(Map.of("q", ArkDecisionRequest.Question.noul("是否合规", "合规", "不合规")))
                .build();
        service().evaluate(request);

        assertTrue(capturedBody.contains("\"type\":\"text\""));
        assertTrue(capturedBody.contains("\"type\":\"image\""));
        assertTrue(capturedBody.contains("\"image_url\":\"https://x/a.png\""));
    }

    @Test
    void shouldValidateQuestionsAndState() {
        ArkDecisionService service = service();
        assertInvalid(() -> service.evaluate(null), "request");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().state("s").questions(Map.of()).build()), "model");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").questions(Map.of()).build()), "state");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state("s").questions(Map.of()).build()),
                "at least 1");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state("s")
                .questions(Map.of("q", ArkDecisionRequest.Question.builder().type("bad").build())).build()), "type");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state("s")
                .questions(Map.of("q", ArkDecisionRequest.Question.choice(Map.of()))).build()), "[1, 255]");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state("s")
                .questions(Map.of("q", ArkDecisionRequest.Question.score(List.of()))).build()), "[1, 10]");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state("")
                .questions(Map.of("q", ArkDecisionRequest.Question.noul("a", "b"))).build()), "blank");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state(List.of("a", Map.of()))
                .questions(Map.of("q", ArkDecisionRequest.Question.noul("a", "b"))).build()), "mix");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state(List.of())
                .questions(Map.of("q", ArkDecisionRequest.Question.noul("a", "b"))).build()), "empty");
        assertInvalid(() -> service.evaluate(ArkDecisionRequest.builder().model("m").state(42)
                .questions(Map.of("q", ArkDecisionRequest.Question.noul("a", "b"))).build()), "state must be");
    }

    @Test
    void shouldNotBeAvailableWithoutApiKey() {
        ArkDecisionService service = new ArkDecisionService(RestClient.builder(), "http://127.0.0.1:1", "");
        assertFalse(service.isAvailable());
        try {
            service.evaluate(ArkDecisionRequest.builder().model("m").state("s")
                    .questions(Map.of("q", ArkDecisionRequest.Question.noul("a", "b"))).build());
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("api key"));
        }
    }

    private ArkDecisionService service() {
        return new ArkDecisionService(RestClient.builder(), baseUrl(), "test-api-key");
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v3";
    }

    /** HttpServer 会把头名规范化为首字母大写（如 Ark-beta-systemone-api），故大小写不敏感查找。 */
    private String header(String name) {
        for (Map.Entry<String, String> e : capturedHeaders.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static void assertInvalid(Runnable runnable, String fragment) {
        try {
            runnable.run();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains(fragment), e.getMessage());
            return;
        }
        throw new AssertionError("expected IllegalArgumentException containing " + fragment);
    }

    private void serve(String body) {
        server.createContext("/", exchange -> {
            capturedPath = exchange.getRequestURI().getPath();
            capturedHeaders = new HashMap<>();
            exchange.getRequestHeaders().forEach((k, v) -> capturedHeaders.put(k, v.get(0)));
            capturedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
