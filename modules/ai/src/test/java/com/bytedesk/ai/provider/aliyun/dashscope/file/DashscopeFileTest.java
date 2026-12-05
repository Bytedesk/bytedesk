/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.file;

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

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E12 持久文件 + E11 临时文件安全约束。
 */
class DashscopeFileTest {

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

    // ────────────────────────────── E12 持久文件 ──────────────────────────────

    @Test
    void uploadBuildsMultipartWithPerFilePurposeAndSanitizedFilename() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"files":[{"file_id":"file-fe-1","filename":"a.jsonl","bytes":12,
                          "created_at":1617981067,"purpose":"fine-tune","status":"processed"}]},
                         "request_id":"req-u"}
                        """).build());
        MockMultipartFile file = new MockMultipartFile("files", "../../etc/passwd.jsonl", "application/octet-stream",
                "hello".getBytes(StandardCharsets.UTF_8));

        DashscopeFileUploadResult result = new DashscopeFileService(support, adminAccess(support))
                .upload(List.of(file), "fine-tune", List.of("desc a"), null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/files", recorded.getUrl().encodedPath());
        String contentType = recorded.getHeaders().get("Content-Type");
        assertTrue(contentType != null && contentType.startsWith("multipart/form-data"), contentType);
        String multipart = recorded.getBody().utf8();
        // path separators are stripped: the part filename must not escape the upload directory
        assertTrue(multipart.contains("filename=\"passwd.jsonl\""), () -> multipart);
        assertFalse(multipart.contains(".."));
        assertTrue(multipart.contains("name=\"purpose\""));
        assertTrue(multipart.contains("fine-tune"));
        assertTrue(multipart.contains("name=\"descriptions\""));

        assertEquals(1, result.getFiles().size());
        assertEquals("file-fe-1", result.getFiles().get(0).getId());
        assertEquals("processed", result.getFiles().get(0).getStatus());
        assertEquals("req-u", result.getRequestId());
    }

    @Test
    void uploadRejectsEmptyOrMissingPurposeBeforeUpstream() {
        DashscopeFileService service = new DashscopeFileService(support, adminAccess(support));
        MockMultipartFile file = new MockMultipartFile("files", "a.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.upload(List.of(), "batch", null, null)).getKind());
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.upload(List.of(file), "", null, null)).getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void listSendsPageParamsAndMapsNativeOutput() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"files":[{"file_id":"f1","filename":"x.txt","bytes":3,"purpose":"batch","status":"processed"}],
                                 "total":1},"request_id":"req-l"}
                        """).build());
        DashscopeFileList list = new DashscopeFileService(support, adminAccess(support)).list(2, 50, null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/files?page_no=2&page_size=50", recorded.getUrl().encodedPath() + "?"
                + recorded.getUrl().encodedQuery());
        assertEquals(1, list.getData().size());
        assertEquals("f1", list.getData().get(0).getId());
        assertEquals(1L, list.getTotal());
    }

    @Test
    void getAndDeleteRequireAdminAndHitFileEndpoint() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"file":{"file_id":"f1","filename":"x.txt","bytes":3,"purpose":"batch","status":"processed"}},
                         "request_id":"req-g"}
                        """).build());
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"request_id":"req-d"}
                        """).build());
        DashscopeFileService nonAdmin = new DashscopeFileService(support, adminAccess(support));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> nonAdmin.get("f1", null)).getKind());
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> nonAdmin.delete("f1", null)).getKind());
        assertEquals(0, server.getRequestCount());

        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true),
                server.url("/api/v1").toString(), "");
        DashscopeFileService admin = new DashscopeFileService(adminSupport, adminAccess(adminSupport));
        DashscopeFileObject file = admin.get("f1", null);
        assertEquals("GET", server.takeRequest().getMethod());
        assertEquals("x.txt", file.getFilename());
        DashscopeFileDeleted deleted = admin.delete("f1", null);
        assertEquals("DELETE", server.takeRequest().getMethod());
        assertEquals("f1", deleted.getId());
        assertTrue(deleted.getDeleted());
    }

    // ────────────────────────────── E11 临时文件 ──────────────────────────────

    @Test
    void tempFileIsDisabledByDefaultAndRejectsWithoutUpstreamCalls() {
        DashscopeTempFileService service = new DashscopeTempFileService(support, false, "sk-dashscope-global");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", "x".getBytes(StandardCharsets.UTF_8));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class, () -> service.upload(file, "qwen3-vl-plus", null));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertFalse(service.isEnabled());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void tempFileRejectsUnsafeUploadHosts() {
        // http scheme
        assertUnsafe("http://dashscope-file-sh.oss-cn-beijing.aliyuncs.com");
        // not an OSS endpoint under aliyuncs.com
        assertUnsafe("https://evil.example.com/upload");
        assertUnsafe("https://dashscope-file-sh.oss-cn-beijing.aliyuncs.com.evil.com");
        // loopback / private even if someone manages to name it like OSS
        assertUnsafe("https://127.0.0.1:9000");
        assertUnsafe("https://localhost");
        assertUnsafe("https://169.254.169.254/latest/meta-data");
    }

    @Test
    void tempFileRejectsBlankModelAndOversizedFileBeforeAnyPolicyCall() {
        DashscopeTempFileService service = new DashscopeTempFileService(support, true, "sk-dashscope-global");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", "x".getBytes(StandardCharsets.UTF_8));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.upload(file, "", null)).getKind());
        assertEquals(0, server.getRequestCount());
        // oversized (> 1GB) rejected without policy call
        MockMultipartFile big = new MockMultipartFile("file", "big.bin", "application/octet-stream",
                new byte[16]) {
            @Override
            public long getSize() {
                return DashscopeTempFileService.MAX_FILE_BYTES + 1;
            }
        };
        AliyunProviderException ex = assertThrows(AliyunProviderException.class, () -> service.upload(big, "m", null));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void sanitizeStripsDirectoryTraversalAndBackslashes() {
        assertEquals("passwd", DashscopeFileService.sanitize("../../etc/passwd"));
        assertEquals("passwd", DashscopeFileService.sanitize("..\\..\\etc\\passwd"));
        assertEquals("file", DashscopeFileService.sanitize("   "));
        assertNull(null);
    }

    private static void assertUnsafe(String host) {
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> DashscopeTempFileService.requireSafeUploadHost(host));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind(), host);
    }
}
