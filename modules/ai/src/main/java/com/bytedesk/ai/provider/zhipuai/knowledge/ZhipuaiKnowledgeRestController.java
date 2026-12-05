package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/zhipuai/knowledge")
@RequiredArgsConstructor
public class ZhipuaiKnowledgeRestController {

    private final ZhipuaiKnowledgeService service;
    private final BytedeskProperties bytedeskProperties;

    @Operation(summary = "Create Zhipuai knowledge base")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create zhipuai knowledge")
    @PostMapping
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> create(@RequestBody ZhipuaiKnowledgeRequest request) {
        return execute(() -> service.create(request));
    }

    @Operation(summary = "List Zhipuai knowledge bases")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list zhipuai knowledge")
    @GetMapping
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> list(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return execute(() -> service.list(page, size));
    }

    @Operation(summary = "Get Zhipuai knowledge base")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get zhipuai knowledge")
    @GetMapping("/{id}")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> detail(@PathVariable String id) {
        return execute(() -> service.detail(id));
    }

    @Operation(summary = "Update Zhipuai knowledge base")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "update zhipuai knowledge")
    @PutMapping("/{id}")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> update(@PathVariable String id,
            @RequestBody ZhipuaiKnowledgeRequest request) {
        return execute(() -> service.update(id, request));
    }

    @Operation(summary = "Delete Zhipuai knowledge base")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete zhipuai knowledge")
    @DeleteMapping("/{id}")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> delete(@PathVariable String id) {
        return execute(() -> service.delete(id));
    }

    @Operation(summary = "Get Zhipuai knowledge capacity")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get zhipuai knowledge capacity")
    @GetMapping("/capacity")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> capacity() {
        return execute(service::capacity);
    }

    @Operation(summary = "Retrieve Zhipuai knowledge")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve zhipuai knowledge")
    @PostMapping("/retrieve")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> retrieve(
            @RequestBody ZhipuaiKnowledgeRetrieveRequest request) {
        return execute(() -> service.retrieve(request));
    }

    @Operation(summary = "Retrieve Zhipuai multimodal knowledge")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve zhipuai multimodal knowledge")
    @PostMapping("/retrieve/omni")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> retrieveOmni(
            @RequestBody ZhipuaiKnowledgeOmniRequest request) {
        return execute(() -> service.retrieveOmni(request));
    }

    @Operation(summary = "List Zhipuai knowledge documents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list zhipuai knowledge documents")
    @GetMapping("/document")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> listDocuments(
            @RequestParam("knowledge_id") String knowledgeId, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size, @RequestParam(required = false) String word) {
        return execute(() -> service.listDocuments(knowledgeId, page, size, word));
    }

    @Operation(summary = "Get Zhipuai knowledge document")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get zhipuai knowledge document")
    @GetMapping("/document/{id}")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> document(@PathVariable String id) {
        return execute(() -> service.document(id));
    }

    @Operation(summary = "Delete Zhipuai knowledge document")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete zhipuai knowledge document")
    @DeleteMapping("/document/{id}")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> deleteDocument(@PathVariable String id) {
        return execute(() -> service.deleteDocument(id));
    }

    @Operation(summary = "Upload Zhipuai knowledge URL documents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "upload zhipuai knowledge URLs")
    @PostMapping("/document/url")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> uploadUrls(
            @RequestBody ZhipuaiKnowledgeUrlUploadRequest request) {
        return execute(() -> service.uploadUrls(request));
    }

    @Operation(summary = "Upload Zhipuai knowledge documents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "upload zhipuai knowledge documents")
    @PostMapping(value = "/document/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> uploadFiles(@PathVariable String id,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(value = "knowledge_type", required = false) Integer knowledgeType,
            @RequestParam(value = "custom_separator", required = false) List<String> customSeparator,
            @RequestParam(value = "sentence_size", required = false) Integer sentenceSize,
            @RequestParam(value = "parse_image", required = false) Boolean parseImage,
            @RequestParam(value = "callback_url", required = false) String callbackUrl,
            @RequestParam(value = "callback_header", required = false) String callbackHeader,
            @RequestParam(value = "word_num_limit", required = false) String wordNumLimit,
            @RequestParam(value = "req_id", required = false) String reqId) {
        return execute(() -> service.uploadFiles(id, files.stream()
                .map(file -> new ZhipuaiKnowledgeService.UploadFile(file.getResource(), file.getOriginalFilename()))
                .toList(), new ZhipuaiKnowledgeUploadOptions(knowledgeType, customSeparator, sentenceSize,
                        parseImage, callbackUrl, callbackHeader, wordNumLimit, reqId)));
    }

    @Operation(summary = "Re-embed Zhipuai knowledge document")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "re-embed zhipuai knowledge document")
    @PostMapping("/document/{id}/embedding")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> reembed(@PathVariable String id,
            @RequestBody(required = false) ZhipuaiKnowledgeCallbackRequest request) {
        return execute(() -> service.reembed(id, request));
    }

    @Operation(summary = "Get Zhipuai knowledge document images")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get zhipuai knowledge document images")
    @PostMapping("/document/{id}/images")
    public ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> documentImages(@PathVariable String id) {
        return execute(() -> service.documentImages(id));
    }

    private ResponseEntity<JsonResult<ZhipuaiKnowledgeResponse>> execute(Supplier<ZhipuaiKnowledgeResponse> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai knowledge service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai knowledge request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Zhipuai knowledge request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
