package com.bytedesk.ai.provider.deepseek.model;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.provider.deepseek.DeepseekProviderAccess;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/provider/deepseek/models")
@RequiredArgsConstructor
public class DeepseekProviderModelRestController {

    private final DeepseekProviderAccess providerAccess;
    private final DeepseekModelService modelService;
    private final DeepseekModelCatalogService catalogService;
    private final AuthService authService;

    @PreAuthorize("hasAuthority('LLM_PROVIDER_READ') and hasAuthority('LLM_MODEL_CREATE')")
    @PostMapping("/sync")
    public ResponseEntity<JsonResult<Integer>> sync(@RequestParam String providerUid) {
        LlmProviderEntity provider = providerAccess.require(providerUid);
        DeepseekModelListResponse response = modelService.list(providerUid);
        return ResponseEntity.ok(JsonResult.success(
                catalogService.addMissing(provider, response, authService.getCurrentUser().getUid())));
    }

    @PreAuthorize("hasAuthority('LLM_PROVIDER_READ') and hasAuthority('LLM_MODEL_DELETE')")
    @GetMapping("/missing")
    public ResponseEntity<JsonResult<List<DeepseekModelCatalogService.MissingModel>>> missing(
            @RequestParam String providerUid) {
        providerAccess.require(providerUid);
        return ResponseEntity.ok(JsonResult.success(catalogService.findMissing(providerUid, modelService.list(providerUid))));
    }

    @PreAuthorize("hasAuthority('LLM_PROVIDER_READ') and hasAuthority('LLM_MODEL_DELETE')")
    @PostMapping("/delete-missing")
    public ResponseEntity<JsonResult<Integer>> deleteMissing(@RequestParam String providerUid,
            @RequestBody List<DeepseekModelCatalogService.MissingModel> confirmedModels) {
        LlmProviderEntity provider = providerAccess.require(providerUid);
        return ResponseEntity.ok(JsonResult.success(
                catalogService.deleteMissing(provider, modelService.list(providerUid), confirmedModels)));
    }

    @ExceptionHandler(DeepseekApiException.class)
    public ResponseEntity<JsonResult<Void>> upstreamError(DeepseekApiException e) {
        log.warn("DeepSeek model list failed: status={}, message={}", e.getStatus(), e.getMessage());
        return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
    }
}
