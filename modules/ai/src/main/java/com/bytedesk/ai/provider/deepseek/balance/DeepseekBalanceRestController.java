/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.balance;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 余额查询接口
 * https://api-docs.deepseek.com/zh-cn/api/get-user-balance/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/user/balance")
@RequiredArgsConstructor
public class DeepseekBalanceRestController {

    private final DeepseekBalanceService balanceService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 查询余额
     * GET http://127.0.0.1:9003/deepseek/user/balance
     */
    @Operation(summary = "Deepseek Get Balance", description = "Query DeepSeek account balance and availability")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek get balance")
    @GetMapping
    public ResponseEntity<JsonResult<DeepseekBalanceResponse>> getBalance(
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek balance service is not available", 500, null));
        }
        if (!balanceService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(balanceService.getBalance(providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek balance request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek balance failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error querying deepseek balance", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
