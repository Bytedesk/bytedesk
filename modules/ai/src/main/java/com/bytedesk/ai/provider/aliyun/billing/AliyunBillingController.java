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
package com.bytedesk.ai.provider.aliyun.billing;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.aliyun.AliyunControllerSupport;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 阿里云百炼账单（E19 / E20）——<b>占位</b>：{@code /api/v1/aliyun/billing/...}。
 *
 * <p>接口与开关已按规划落地，但调用逻辑待官方 SDK 发布到 Maven Central 后实现（见
 * {@link AliyunBillingService}）。当前无论是否开启均返回 503，不会发起任何上游请求。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/billing")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun Billing", description = "Aliyun Bailian billing APIs (placeholder until the official SDK is available)")
public class AliyunBillingController {

    private final AliyunBillingService billingService;

    private final AliyunControllerSupport controllerSupport;

    /** GET /api/v1/aliyun/billing/overview?billMonth=YYYY-MM&groupByCode=MAAS_TYPE */
    @Operation(summary = "Billing Overview (placeholder)", description = "GetBillingOverview. Not implemented: the official modelstudio-20260210 SDK is not yet published to Maven Central; returns 503.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun billing overview")
    @GetMapping("/overview")
    public ResponseEntity<?> overview(
            @RequestParam("billMonth") String billMonth,
            @RequestParam("groupByCode") String groupByCode) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(billingService.overview(billMonth, groupByCode)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/billing/trend?granularity=DAY&start=YYYY-MM-DD&end=YYYY-MM-DD&groupByCode=BASE_MODEL */
    @Operation(summary = "Billing Trend (placeholder)", description = "GetBillingTrend. Not implemented: the official modelstudio-20260210 SDK is not yet published to Maven Central; returns 503.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun billing trend")
    @GetMapping("/trend")
    public ResponseEntity<?> trend(
            @RequestParam("granularity") String granularity,
            @RequestParam("start") String start,
            @RequestParam("end") String end,
            @RequestParam("groupByCode") String groupByCode) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(billingService.trend(granularity, start, end, groupByCode)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
