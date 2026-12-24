package com.bytedesk.ai.evaluation.dataset;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EvalDatasetService {

    private static final int MAX_TASKS_JSON_LENGTH = 1_048_576;
    private static final int MAX_PAGE_SIZE = 100;

    private final EvalDatasetRepository datasetRepository;
    private final EvalDatasetVersionRepository versionRepository;
    private final AuthService authService;
    private final UidUtils uidUtils;
    private final ObjectMapper objectMapper;

    public Page<EvalDatasetResponse> queryByOrg(EvalDatasetRequest request) {
        request = requireRequest(request);
        String orgUid = requireOrgUid(authService.requireUser());
        int pageNumber = Math.max(0, request.getPageNumber());
        int pageSize = Math.max(1, Math.min(request.getPageSize(), MAX_PAGE_SIZE));
        Sort sort = Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Pageable pageable = PageRequest.of(pageNumber, pageSize, sort);
        return datasetRepository.findByOrgUidAndDeletedFalse(orgUid, pageable)
                .map(this::toResponse);
    }

    public EvalDatasetDetailResponse queryByUid(EvalDatasetRequest request) {
        request = requireRequest(request);
        String uid = requireValue(request.getUid(), "dataset uid");
        String orgUid = requireOrgUid(authService.requireUser());
        EvalDatasetEntity dataset = requireDataset(uid, orgUid);
        return toDetail(dataset, orgUid);
    }

    @Transactional
    public EvalDatasetDetailResponse create(EvalDatasetRequest request) {
        request = requireRequest(request);
        UserEntity user = authService.requireUser();
        String orgUid = requireOrgUid(user);
        EvalDatasetEntity dataset = EvalDatasetEntity.builder()
                .uid(uidUtils.getUid())
                .orgUid(orgUid)
                .userUid(user.getUid())
                .name(requireName(request.getName()))
                .description(normalizeDescription(request.getDescription()))
                .build();
        dataset = datasetRepository.save(dataset);

        EvalDatasetVersionEntity version = EvalDatasetVersionEntity.builder()
                .uid(uidUtils.getUid())
                .datasetUid(dataset.getUid())
                .orgUid(orgUid)
                .userUid(user.getUid())
                .versionNumber(1)
                .status(EvalDatasetVersionStatusEnum.DRAFT.name())
                .tasksJson("[]")
                .taskCount(0)
                .build();
        version = versionRepository.save(version);
        return toDetail(dataset, version);
    }

    @Transactional
    public EvalDatasetResponse update(EvalDatasetRequest request) {
        request = requireRequest(request);
        String orgUid = requireOrgUid(authService.requireUser());
        EvalDatasetEntity dataset = requireDataset(requireValue(request.getUid(), "dataset uid"), orgUid);
        if (request.getName() != null) {
            dataset.setName(requireName(request.getName()));
        }
        if (request.getDescription() != null) {
            dataset.setDescription(normalizeDescription(request.getDescription()));
        }
        return toResponse(datasetRepository.save(dataset));
    }

    @Transactional
    public void delete(EvalDatasetRequest request) {
        request = requireRequest(request);
        String orgUid = requireOrgUid(authService.requireUser());
        String datasetUid = requireValue(request.getUid(), "dataset uid");
        EvalDatasetEntity dataset = datasetRepository.lockByUidAndOrgUidAndNotDeleted(datasetUid, orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset not found"));
        dataset.setDeleted(true);
        datasetRepository.save(dataset);
        List<EvalDatasetVersionEntity> versions = versionRepository
                .findByDatasetUidAndOrgUidAndDeletedFalse(dataset.getUid(), orgUid);
        versions.forEach(version -> version.setDeleted(true));
        versionRepository.saveAll(versions);
    }

    @Transactional
    public EvalDatasetDetailResponse createVersion(EvalDatasetRequest request) {
        request = requireRequest(request);
        UserEntity user = authService.requireUser();
        String orgUid = requireOrgUid(user);
        String datasetUid = requireValue(request.getDatasetUid(), "dataset uid");
        EvalDatasetEntity dataset = datasetRepository.lockByUidAndOrgUidAndNotDeleted(datasetUid, orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset not found"));
        List<EvalDatasetVersionEntity> versions = versionRepository
                .findByDatasetUidAndOrgUidAndDeletedFalseOrderByVersionNumberDesc(datasetUid, orgUid);
        Optional<EvalDatasetVersionEntity> latest = versions.stream().findFirst();
        if (latest.isPresent()
                && EvalDatasetVersionStatusEnum.DRAFT.name().equals(latest.get().getStatus())) {
            throw ApiException.status(409, "EVAL_DRAFT_EXISTS",
                    "Publish the current draft before creating another version", false);
        }

        EvalDatasetVersionEntity source = latest.orElse(null);
        EvalDatasetVersionEntity version = EvalDatasetVersionEntity.builder()
                .uid(uidUtils.getUid())
                .datasetUid(datasetUid)
                .orgUid(orgUid)
                .userUid(user.getUid())
                .versionNumber(source == null ? 1 : source.getVersionNumber() + 1)
                .status(EvalDatasetVersionStatusEnum.DRAFT.name())
                .tasksJson(source == null ? "[]" : source.getTasksJson())
                .taskCount(source == null ? 0 : source.getTaskCount())
                .build();
        return toDetail(dataset, versionRepository.save(version));
    }

    @Transactional
    public EvalDatasetVersionResponse updateTasks(EvalDatasetRequest request) {
        request = requireRequest(request);
        String orgUid = requireOrgUid(authService.requireUser());
        EvalDatasetVersionEntity version = requireVersionForUpdate(request.getVersionUid(), orgUid);
        requireDraft(version);
        requireDataset(version.getDatasetUid(), orgUid);
        JsonNode tasks = parseTasks(request.getTasksJson());
        version.setTasksJson(writeJson(tasks));
        version.setTaskCount(tasks.size());
        version.setContentHash(null);
        return toVersionResponse(versionRepository.save(version));
    }

    @Transactional
    public EvalDatasetDetailResponse publishVersion(EvalDatasetRequest request) {
        request = requireRequest(request);
        String orgUid = requireOrgUid(authService.requireUser());
        EvalDatasetVersionEntity version = requireVersionForUpdate(request.getVersionUid(), orgUid);
        requireDraft(version);
        JsonNode tasks = parseTasks(version.getTasksJson());
        if (tasks.isEmpty()) {
            throw ApiException.badRequest("EVAL_DATASET_EMPTY", "A dataset version must contain at least one task");
        }
        EvalDatasetEntity dataset = requireDataset(version.getDatasetUid(), orgUid);
        version.setStatus(EvalDatasetVersionStatusEnum.PUBLISHED.name());
        version.setContentHash(sha256(writeJson(tasks)));
        versionRepository.save(version);
        return toDetail(dataset, version);
    }

    private EvalDatasetVersionEntity requireVersionForUpdate(String versionUid, String orgUid) {
        return versionRepository.lockByUidAndOrgUidAndNotDeleted(requireValue(versionUid, "version uid"), orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset version not found"));
    }

    private void requireDraft(EvalDatasetVersionEntity version) {
        if (!EvalDatasetVersionStatusEnum.DRAFT.name().equals(version.getStatus())) {
            throw ApiException.status(409, "EVAL_VERSION_IMMUTABLE", "Published dataset versions are immutable",
                    false);
        }
    }

    private EvalDatasetEntity requireDataset(String uid, String orgUid) {
        return datasetRepository.findByUidAndOrgUidAndDeletedFalse(uid, orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset not found"));
    }

    private EvalDatasetDetailResponse toDetail(EvalDatasetEntity dataset, String orgUid) {
        EvalDatasetVersionEntity latest = versionRepository
                .findByDatasetUidAndOrgUidAndDeletedFalseOrderByVersionNumberDesc(dataset.getUid(), orgUid)
                .stream().findFirst().orElse(null);
        return toDetail(dataset, latest);
    }

    private EvalDatasetDetailResponse toDetail(EvalDatasetEntity dataset, EvalDatasetVersionEntity latest) {
        return EvalDatasetDetailResponse.builder()
                .dataset(toResponse(dataset))
                .latestVersion(latest == null ? null : toVersionResponse(latest))
                .build();
    }

    private EvalDatasetResponse toResponse(EvalDatasetEntity entity) {
        return EvalDatasetResponse.builder()
                .uid(entity.getUid())
                .name(entity.getName())
                .description(entity.getDescription())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private EvalDatasetVersionResponse toVersionResponse(EvalDatasetVersionEntity entity) {
        return EvalDatasetVersionResponse.builder()
                .uid(entity.getUid())
                .datasetUid(entity.getDatasetUid())
                .versionNumber(entity.getVersionNumber())
                .status(entity.getStatus())
                .tasksJson(entity.getTasksJson())
                .taskCount(entity.getTaskCount())
                .contentHash(entity.getContentHash())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private JsonNode parseTasks(String tasksJson) {
        if (!StringUtils.hasText(tasksJson) || tasksJson.length() > MAX_TASKS_JSON_LENGTH) {
            throw ApiException.badRequest("EVAL_TASKS_INVALID", "Task JSON is required and must be at most 1 MiB");
        }
        try {
            JsonNode tasks = objectMapper.readTree(tasksJson);
            if (tasks == null || !tasks.isArray()) {
                throw ApiException.badRequest("EVAL_TASKS_INVALID", "Task JSON must be an array");
            }
            Set<String> ids = new HashSet<>();
            for (JsonNode task : tasks) {
                if (!task.isObject()) {
                    throw ApiException.badRequest("EVAL_TASKS_INVALID",
                            "Each task must be an object with a non-empty string id");
                }
                JsonNode id = task.get("id");
                if (id == null || !id.isTextual() || !StringUtils.hasText(id.asText())) {
                    throw ApiException.badRequest("EVAL_TASKS_INVALID",
                            "Each task must be an object with a non-empty string id");
                }
                if (!id.asText().equals(id.asText().trim())) {
                    throw ApiException.badRequest("EVAL_TASKS_INVALID", "Task ids cannot have surrounding whitespace");
                }
                if (!ids.add(id.asText())) {
                    throw ApiException.badRequest("EVAL_TASK_ID_DUPLICATE", "Task ids must be unique");
                }
            }
            return tasks;
        } catch (JsonProcessingException exception) {
            throw ApiException.badRequest("EVAL_TASKS_INVALID", "Task JSON is malformed");
        }
    }

    private String writeJson(JsonNode value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize validated dataset tasks", exception);
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String requireOrgUid(UserEntity user) {
        return requireValue(user.getOrgUid(), "active organization");
    }

    private EvalDatasetRequest requireRequest(EvalDatasetRequest request) {
        if (request == null) {
            throw ApiException.badRequest("EVAL_REQUEST_REQUIRED", "Request body is required");
        }
        return request;
    }

    private String requireName(String name) {
        String value = requireValue(name, "dataset name").trim();
        if (value.length() > 128) {
            throw ApiException.badRequest("EVAL_DATASET_NAME_INVALID", "Dataset name must be at most 128 characters");
        }
        return value;
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String value = description.trim();
        if (value.length() > 1000) {
            throw ApiException.badRequest("EVAL_DATASET_DESCRIPTION_INVALID",
                    "Dataset description must be at most 1000 characters");
        }
        return value;
    }

    private String requireValue(String value, String label) {
        if (!StringUtils.hasText(value)) {
            throw ApiException.badRequest("EVAL_REQUIRED_FIELD", label + " is required");
        }
        return value.trim();
    }
}
