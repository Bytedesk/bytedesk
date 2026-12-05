package com.bytedesk.ai.provider.deepseek.ocr;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

/**
 * {@link DeepseekOcrService} 单元测试：覆盖官方约束校验、multipart 字段顺序
 * （purpose 必须排在 file 之前）、按页响应解析（含特殊标记与截断标记）。
 */
class DeepseekOcrServiceTest {

    private static final String DOCUMENTED_RESPONSE = """
            {"id":"ocr-9b2f4c1e-5d7a-4e3b-8f21-6c0a9d4e7b12","object":"ocr.result","created":1762790000,
             "purpose":"text_recognition","page_count":1,
             "pages":[{"index":0,"text":"DeepSeek API\\n\\nDeepSeek API 使用与 OpenAI、Anthropic 兼容的 API 格式。","finish_reason":"stop"}],
             "usage":{"input_tokens":1536,"output_tokens":412,"total_tokens":1948}}
            """;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekOcrService service;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekOcrService(
                new DeepseekRestClientFactory(builder,
                        new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
    }

    private static ByteArrayResource resource(byte[] bytes, String name) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return name;
            }
        };
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptBothPurposes() {
        assertDoesNotThrow(() -> DeepseekOcrService.validate(resource(new byte[] { 1 }, "a.pdf"), "a.pdf",
                DeepseekOcrService.PURPOSE_TEXT_RECOGNITION));
        assertDoesNotThrow(() -> DeepseekOcrService.validate(resource(new byte[] { 1 }, "a.docx"), "a.docx",
                DeepseekOcrService.PURPOSE_RICH_LAYOUT_RECOGNITION));
    }

    @Test
    void validateShouldRejectBadInput() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                resource(new byte[] { 1 }, "a.pdf"), "a.pdf", "user_data"));
        assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                resource(new byte[] { 1 }, "a.pdf"), "a.pdf", " "));
        assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                resource(new byte[] { 1 }, "a.pdf"), null, DeepseekOcrService.PURPOSE_TEXT_RECOGNITION));
        assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                resource(new byte[0], "a.pdf"), "a.pdf", DeepseekOcrService.PURPOSE_TEXT_RECOGNITION));
        assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                null, "a.pdf", DeepseekOcrService.PURPOSE_TEXT_RECOGNITION));
    }

    @Test
    void validateShouldRejectFileOver100MiB() {
        byte[] big = new byte[(int) DeepseekOcrService.MAX_FILE_SIZE + 1];
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> DeepseekOcrService.validate(
                resource(big, "a.pdf"), "a.pdf", DeepseekOcrService.PURPOSE_TEXT_RECOGNITION));
        assertTrue(e.getMessage().contains("100 MiB"));
    }

    // ────────────────────────────── multipart order + parsing ──────────────────────────────

    @Test
    void recognizeShouldPlacePurposeBeforeFileAndParsePages() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/ocr"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(request -> {
                    String body = request.getBody().toString();
                    int purposeIndex = body.indexOf("name=\"purpose\"");
                    int fileIndex = body.indexOf("name=\"file\"");
                    assertTrue(purposeIndex >= 0 && fileIndex >= 0);
                    assertTrue(purposeIndex < fileIndex, "purpose must precede file (official requirement)");
                    assertTrue(body.contains("filename=\"document.pdf\""));
                })
                .andRespond(withSuccess(DOCUMENTED_RESPONSE, MediaType.APPLICATION_JSON));

        DeepseekOcrResponse response = service.recognize(resource("%PDF-1.4".getBytes(StandardCharsets.ISO_8859_1),
                "document.pdf"), "document.pdf", DeepseekOcrService.PURPOSE_TEXT_RECOGNITION, null);

        assertEquals("ocr-9b2f4c1e-5d7a-4e3b-8f21-6c0a9d4e7b12", response.getId());
        assertEquals("ocr.result", response.getObject());
        assertEquals(1762790000L, response.getCreated());
        assertEquals("text_recognition", response.getPurpose());
        assertEquals(1, response.getPageCount());
        assertEquals(1, response.getPages().size());
        DeepseekOcrResponse.OcrPage page = response.getPages().get(0);
        assertEquals(0, page.getIndex());
        assertEquals("stop", page.getFinishReason());
        assertFalse(page.isTruncated());
        assertTrue(page.getText().startsWith("DeepSeek API"));
        assertEquals(1536L, response.getUsage().getInputTokens());
        assertEquals(412L, response.getUsage().getOutputTokens());
        assertEquals(1948L, response.getUsage().getTotalTokens());
        assertEquals(page.getText(), response.getPlainText());
        server.verify();
    }

    @Test
    void recognizeShouldKeepLayoutMarkersAndFlagTruncatedPages() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/ocr"))
                .andRespond(withSuccess("""
                        {"id":"ocr-1","object":"ocr.result","created":1,"purpose":"rich_layout_recognition","page_count":2,
                         "pages":[
                           {"index":0,"text":"<｜ref｜>标题<｜/ref｜><｜box｜>[[52, 40, 948, 96]]<｜/box｜>","finish_reason":"stop"},
                           {"index":1,"text":"truncated tail","finish_reason":"length"}
                         ],
                         "usage":{"input_tokens":10,"output_tokens":5,"total_tokens":15}}
                        """, MediaType.APPLICATION_JSON));

        DeepseekOcrResponse response = service.recognize(resource(new byte[] { 1 }, "a.pdf"), "a.pdf",
                DeepseekOcrService.PURPOSE_RICH_LAYOUT_RECOGNITION, null);

        assertEquals(2, response.getPageCount());
        // 特殊标记与坐标原样保留，不做清理
        assertTrue(response.getPages().get(0).getText().contains("<｜box｜>[[52, 40, 948, 96]]"));
        assertFalse(response.getPages().get(0).isTruncated());
        assertTrue(response.getPages().get(1).isTruncated(), "finish_reason=length means the page text is incomplete");
        assertEquals(2, response.getPlainText().split("\n").length, "plain text joins pages with newline");
    }

    @Test
    void recognizeShouldTolerateMissingUsage() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/ocr"))
                .andRespond(withSuccess("""
                        {"id":"ocr-2","object":"ocr.result","created":1,"purpose":"text_recognition","page_count":0,"pages":[]}
                        """, MediaType.APPLICATION_JSON));

        DeepseekOcrResponse response = service.recognize(resource(new byte[] { 1 }, "a.png"), "a.png",
                DeepseekOcrService.PURPOSE_TEXT_RECOGNITION, null);

        assertEquals(0, response.getPageCount());
        assertTrue(response.getPages().isEmpty());
        assertEquals("", response.getPlainText());
        org.junit.jupiter.api.Assertions.assertNull(response.getUsage());
    }

    @Test
    void recognizeShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/ocr"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Failed to recognize the file: the document has more than 1000 pages\",\"type\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.BAD_REQUEST));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.recognize(resource(new byte[] { 1 }, "a.pdf"), "a.pdf",
                        DeepseekOcrService.PURPOSE_TEXT_RECOGNITION, null));

        assertEquals(400, e.getStatus());
        assertTrue(e.getMessage().contains("more than 1000 pages"));
    }
}
