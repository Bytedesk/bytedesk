package com.bytedesk.ai.provider.deepseek.balance;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekProviderAccess;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/provider/deepseek")
@RequiredArgsConstructor
public class DeepseekProviderBalanceRestController {

    private final DeepseekBalanceService balanceService;
    private final DeepseekProviderAccess providerAccess;

    @PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
    @GetMapping("/balance")
    public ResponseEntity<JsonResult<DeepseekBalanceResponse>> getBalance(@RequestParam String providerUid) {
        providerAccess.require(providerUid);
        try {
            return ResponseEntity.ok(JsonResult.success(balanceService.getBalance(providerUid)));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek balance failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        }
    }
}
