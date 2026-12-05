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
package com.bytedesk.ai.provider.aliyun.openai.file;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.adminAccess;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileDeleted;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileList;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileObject;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E13：OpenAI 兼容文件上传 / 游标列表 / 管理员门禁。
 */
class AliyunOpenaiFileTest {

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), "",
                server.url("/compatible-mode/v1").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void uploadPostsMultipartFileAndPurpose() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"id":"file-fe-1","object":"file","bytes":5,"created_at":1617981067,
                         "filename":"a.txt","purpose":"file-extract","status":"processed"}
                        """).build());
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        DashscopeFileObject result = new AliyunOpenaiFileService(support, adminAccess(support)).upload(file, "file-extract", null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-mode/v1/files", recorded.getUrl().encodedPath());
        assertTrue(recorded.getHeaders().get("Content-Type").startsWith("multipart/form-data"));
        String body = recorded.getBody().utf8();
        assertTrue(body.contains("name=\"file\"; filename=\"a.txt\""));
        assertTrue(body.contains("name=\"purpose\""));
        assertTrue(body.contains("file-extract"));
        assertEquals("file-fe-1", result.getId());
        assertEquals("a.txt", result.getFilename());
        assertEquals(5L, result.getBytes());
    }

    @Test
    void listSendsCursorAndClampsLimit() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"object":"list","data":[{"id":"f1","object":"file","filename":"a.txt","purpose":"batch"}],
                         "has_more":true}
                        """).build());
        DashscopeFileList list = new AliyunOpenaiFileService(support, adminAccess(support))
                .list("file-cursor", 5000, "batch", "1700000000", "1701000000", null);

        RecordedRequest recorded = server.takeRequest();
        String query = recorded.getUrl().encodedQuery();
        assertTrue(query.contains("limit=2000"), query);
        assertTrue(query.contains("after=file-cursor"), query);
        assertTrue(query.contains("purpose=batch"), query);
        assertTrue(query.contains("create_before=1700000000"), query);
        assertTrue(query.contains("create_after=1701000000"), query);
        assertEquals(1, list.getData().size());
        assertTrue(list.getHasMore());
    }

    @Test
    void getAndDeleteRequireAdmin() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"id":"f1","object":"file","filename":"a.txt","purpose":"batch","deleted":true}
                        """).build());
        AliyunOpenaiFileService nonAdmin = new AliyunOpenaiFileService(support, adminAccess(support));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> nonAdmin.get("f1", null)).getKind());
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> nonAdmin.delete("f1", null)).getKind());

        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true), "",
                server.url("/compatible-mode/v1").toString());
        AliyunOpenaiFileService admin = new AliyunOpenaiFileService(adminSupport, adminAccess(adminSupport));
        DashscopeFileDeleted deleted = admin.delete("f1", null);
        RecordedRequest recorded = server.takeRequest();
        assertEquals("DELETE", recorded.getMethod());
        assertEquals("/compatible-mode/v1/files/f1", recorded.getUrl().encodedPath());
        assertEquals("f1", deleted.getId());
        assertTrue(deleted.getDeleted());
    }

    @Test
    void uploadRejectsMissingPurposeBeforeUpstream() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new AliyunOpenaiFileService(support, adminAccess(support)).upload(file, null, null));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertEquals(0, server.getRequestCount());
        assertFalse(server.takeRequest(0, java.util.concurrent.TimeUnit.MILLISECONDS) != null);
    }
}
