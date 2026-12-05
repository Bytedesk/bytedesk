/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.model;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.adminAccess;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.LimitItem;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.LimitUpdate;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.ModelsQuery;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.PermissionItem;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.PermissionUpdate;
import com.bytedesk.ai.provider.aliyun.dashscope.model.DashscopeModelRequests.Raw;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E14–E18：重复参数名数组、限流 / 授权的校验与管理员门禁、响应透传。
 */
class DashscopeModelServiceTest {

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

    @Test
    void listModelsSendsRepeatedQueryNamesNeverCommaJoined() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"data":[{"model":"qwen3.8-max","capabilities":["TG","Reasoning"]}],"request_id":"req-m"}
                        """).build());
        ModelsQuery query = new ModelsQuery();
        query.setCapabilities(List.of("TG", "Reasoning"));
        query.setProviders(List.of("alibaba"));
        query.setSupports(List.of("function_call"));
        query.setPageSize(5);

        Raw raw = new DashscopeModelService(support, adminAccess(support)).listModels(query);

        RecordedRequest recorded = server.takeRequest();
        String query1 = recorded.getUrl().encodedQuery();
        assertTrue(query1.contains("capabilities=TG"), query1);
        assertTrue(query1.contains("capabilities=Reasoning"), query1);
        assertFalse(query1.contains("capabilities=TG%2CReasoning") || query1.contains("capabilities=TG,Reasoning"),
                "array params must be repeated, not comma-joined: " + query1);
        assertTrue(query1.contains("providers=alibaba"), query1);
        assertTrue(query1.contains("supports=function_call"), query1);
        assertTrue(query1.contains("page_no=1") && query1.contains("page_size=5"), query1);
        assertEquals("/api/v1/models", recorded.getUrl().encodedPath());
        assertEquals(1, raw.getData().size());
        assertEquals("req-m", raw.getRequestId());
    }

    @Test
    void listLimitsSendsSnakeCasePagination() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"limits":[]},"request_id":"req-l"}
                        """).build());
        DashscopeModelRequests.LimitsQuery query = new DashscopeModelRequests.LimitsQuery();
        query.setModel("qwen3.8-max");
        query.setPageNo(3);
        query.setPageSize(999);
        new DashscopeModelService(support, adminAccess(support)).listLimits(query);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/models/limits", recorded.getUrl().encodedPath());
        String q = recorded.getUrl().encodedQuery();
        assertTrue(q.contains("model=qwen3.8-max") && q.contains("page_no=3") && q.contains("page_size=100"), q);
    }

    @Test
    void updateLimitsRequiresAdminAndSendsSnakeCaseBody() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"request_id":"req-u"}
                        """).build());
        LimitUpdate request = new LimitUpdate();
        LimitItem item = new LimitItem();
        item.setModel("qwen-plus");
        item.setOperationType("OVERLAY");
        item.setRequestLimit(60L);
        item.setRequestLimitPeriod(60);
        item.setUsageLimit(100000L);
        item.setUsageLimitPeriod(60);
        request.setModels(List.of(item));

        DashscopeModelService nonAdmin = new DashscopeModelService(support, adminAccess(support));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> nonAdmin.updateLimits(request)).getKind());
        assertEquals(0, server.getRequestCount());

        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true),
                server.url("/api/v1").toString(), "");
        Raw raw = new DashscopeModelService(adminSupport, adminAccess(adminSupport)).updateLimits(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/api/v1/models/limits", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("OVERLAY", body.path("models").get(0).path("operation_type").asText());
        assertEquals(60, body.path("models").get(0).path("request_limit").asLong());
        assertEquals(100000, body.path("models").get(0).path("usage_limit").asLong());
        assertEquals("req-u", raw.getRequestId());
    }

    @Test
    void updateLimitsValidatesOperationAndDeleteSemantics() {
        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true),
                server.url("/api/v1").toString(), "");
        DashscopeModelService admin = new DashscopeModelService(adminSupport, adminAccess(adminSupport));

        LimitItem bad = new LimitItem();
        bad.setModel("m");
        bad.setOperationType("UPSERT");
        LimitUpdate request = new LimitUpdate();
        request.setModels(List.of(bad));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> admin.updateLimits(request)).getKind());

        LimitItem deleteWithLimits = new LimitItem();
        deleteWithLimits.setModel("m");
        deleteWithLimits.setOperationType("DELETE");
        deleteWithLimits.setRequestLimit(10L);
        request.setModels(List.of(deleteWithLimits));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class, () -> admin.updateLimits(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertTrue(ex.getMessage().contains("DELETE"));

        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> admin.updateLimits(new LimitUpdate())).getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void updatePermissionsAcceptsAccessAllEntitiesOrModels() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"request_id":"req-p"}
                        """).build());
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"request_id":"req-p2"}
                        """).build());
        AliyunRestClientSupport adminSupport = support(providers(), authServiceFor(user("org-a", true), true),
                server.url("/api/v1").toString(), "");
        DashscopeModelService admin = new DashscopeModelService(adminSupport, adminAccess(adminSupport));

        PermissionUpdate all = new PermissionUpdate();
        all.setAccessAllEntities("OPEN");
        admin.updatePermissions(all);
        JsonNode body1 = MAPPER.readTree(server.takeRequest().getBody().utf8());
        assertEquals("OPEN", body1.path("access_all_entities").asText());
        assertTrue(body1.path("models").isMissingNode());

        PermissionUpdate perModel = new PermissionUpdate();
        PermissionItem item = new PermissionItem();
        item.setModel("qwen-plus");
        item.setInference(true);
        item.setDeploy(false);
        perModel.setModels(List.of(item));
        admin.updatePermissions(perModel);
        RecordedRequest second = server.takeRequest();
        assertEquals("/api/v1/models/permissions", second.getUrl().encodedPath());
        JsonNode body2 = MAPPER.readTree(second.getBody().utf8());
        assertEquals("qwen-plus", body2.path("models").get(0).path("model").asText());
        assertTrue(body2.path("models").get(0).path("inference").asBoolean());
        assertFalse(body2.path("models").get(0).path("deploy").asBoolean());
        // unspecified fields are omitted (upstream treats null as unchanged)
        assertTrue(body2.path("models").get(0).path("finetune").isMissingNode());

        PermissionUpdate invalid = new PermissionUpdate();
        invalid.setAccessAllEntities("MAYBE");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> admin.updatePermissions(invalid)).getKind());
    }
}
