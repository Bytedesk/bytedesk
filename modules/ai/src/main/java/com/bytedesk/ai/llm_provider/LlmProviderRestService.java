/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-09-25 13:49:26
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-16 11:13:27
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.llm_provider;

import java.util.List;
import java.util.Optional;

import org.modelmapper.ModelMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Description;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.llm_provider.LlmProviderJsonLoader.ProviderJson;
import com.bytedesk.core.base.BaseRestService;
import com.bytedesk.core.llm.LlmProviderConfigDefault;
import com.bytedesk.core.constant.AvatarConsts;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.llm.LlmConfigUtils;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.uid.UidUtils;

import lombok.AllArgsConstructor;
import org.springframework.core.env.Environment;

@Service
@AllArgsConstructor
@Description("LLM Provider Service - Large Language Model provider management and configuration service")
public class LlmProviderRestService extends BaseRestService<LlmProviderEntity, LlmProviderRequest, LlmProviderResponse> {

    private final LlmProviderRepository llmProviderRepository;

    private final ModelMapper modelMapper;

    private final UidUtils uidUtils;

    private final Environment environment;

    @Override
    protected Specification<LlmProviderEntity> createSpecification(LlmProviderRequest request) {
        return LlmProviderSpecification.search(request, authService);
    }

    @Override
    protected Page<LlmProviderEntity> executePageQuery(Specification<LlmProviderEntity> spec, Pageable pageable) {
        return llmProviderRepository.findAll(spec, pageable);
    }

    // 注意：Spring Cache 对 Optional 返回值会进行“解包”，SpEL 中 #result 可能是实体而非 Optional。
    // 因此 unless 不能写 #result.isEmpty()，否则会触发 SpelEvaluationException。
    // 使用位置参数避免依赖编译参数 `-parameters`（否则 #uid 可能解析为 null，导致 key 为 null 报错）
    @Cacheable(value = "provider", key = "#root.args[0]", condition = "#root.args[0] != null", unless = "#result == null")
    @Override
    public Optional<LlmProviderEntity> findByUid(String uid) {
        return llmProviderRepository.findByUid(uid);
    }

    @Cacheable(value = "provider", key = "#root.args[0] + '-' + #root.args[1]", condition = "#root.args[0] != null && #root.args[1] != null", unless = "#result == null")
    public Optional<LlmProviderEntity> findByTypeAndOrgUid(String type, String orgUid) {
        return llmProviderRepository.findByTypeAndLevelAndOrgUidAndDeletedFalse(type, LevelEnum.ORGANIZATION.name(), orgUid);
    }

    @Cacheable(value = "provider", key = "#root.args[0] + '-' + #root.args[1]", condition = "#root.args[0] != null && #root.args[1] != null", unless = "#result == null || #result.isEmpty()")
    public List<LlmProviderEntity> findByType(String type, String level) {
        return llmProviderRepository.findByTypeAndLevelAndDeletedFalse(type, level);
    }

    public List<LlmProviderEntity> findByStatusAndLevel(String status, String level) {
        return llmProviderRepository.findByStatusAndLevelAndDeletedFalse(status, level);
    }

    public Boolean existsByTypeAndLevel(String type, String level) {
        return llmProviderRepository.existsByTypeAndLevelAndDeletedFalse(type, level);
    }

    public Boolean existsByTypeAndLevelAndStatus(String type, String level, String status) {
        return llmProviderRepository.existsByTypeAndLevelAndStatusAndDeletedFalse(type, level, status);
    }

    public Boolean existsByTypeAndLevelAndOrgUid(String type, String level, String orgUid) {
        return llmProviderRepository.existsByTypeAndLevelAndOrgUidAndDeletedFalse(type, level, orgUid);
    }

    // 组织级精确查询（初始化器使用，不走缓存：save() 不清 provider 缓存，避免读到更新前的过期状态）
    public Optional<LlmProviderEntity> findByTypeAndLevelAndOrgUid(String type, String level, String orgUid) {
        return llmProviderRepository.findByTypeAndLevelAndOrgUidAndDeletedFalse(type, level, orgUid);
    }

    @CacheEvict(value = "provider", allEntries = true, beforeInvocation = true)
    @Override
    public LlmProviderResponse create(LlmProviderRequest request) {
        // 
        LlmProviderEntity entity = modelMapper.map(request, LlmProviderEntity.class);
        entity.setUid(uidUtils.getUid());
        // apiStyle：null/缺省归一为 CHAT_COMPLETIONS
        entity.setApiStyle(resolveApiStyle(request.getApiStyle(), entity.getType(), null));
        // 持久化前对齐 type：ModelMapper 已将 BaseRequest.type 映射到 entity.type，此处仅保证非空
        if (!StringUtils.hasText(entity.getType())) {
            entity.setType(LlmProviderConstants.ZHIPUAI);
        }
        //
        LlmProviderEntity savedProvider = save(entity);
        if (savedProvider == null) {
            throw new RuntimeException("create provider failed");
        }
        return convertToResponse(savedProvider);
    }

    public LlmProviderResponse createFromProviderJson(String providerType, ProviderJson providerJson, String level, String orgUid) {

        LlmProviderRequest request = LlmProviderRequest.builder()
                // .name(providerType)
                .nickname(providerJson.getNickname())
                .type(providerType)
                .logo(AvatarConsts.getLlmThreadDefaultAvatarBaseUrl() + providerJson.getLogo())
                .baseUrl(providerJson.getBaseUrl())
                .webUrl(providerJson.getWebUrl())
                .modelListUrl(providerJson.getModelListUrl())
                .status(providerJson.getStatus())
                .orgUid(orgUid)
                .level(level)
                .build();

        return create(request);
    }

    @CacheEvict(value = "provider", allEntries = true, beforeInvocation = true)
    @Override
    public LlmProviderResponse update(LlmProviderRequest request) {
        Optional<LlmProviderEntity> optional = llmProviderRepository.findByUid(request.getUid());
        if (optional.isPresent()) {
            LlmProviderEntity entity = optional.get();
            // ModelMapper skipNull=true：request 未提交 apiStyle 时保留数据库现值，不会被清空
            String previousApiStyle = entity.getApiStyle();
            modelMapper.map(request, entity);
            // request 未提交 apiStyle 时保留数据库现值（skipNull 映射不会清空）
            entity.setApiStyle(resolveApiStyle(request.getApiStyle(), entity.getType(), previousApiStyle));
            // 
            // entity.setType(request.getType());
            // entity.setNickname(request.getNickname());
            // entity.setDescription(request.getDescription());
            // entity.setLogo(request.getLogo());
            // // 
            // entity.setApiUrl(request.getApiUrl());
            // entity.setApiKey(request.getApiKey());
            // entity.setWebUrl(request.getWebUrl());
            // entity.setStatus(request.getStatus());
            // // 
            // entity.setEnabled(request.getEnabled());
            // 
            LlmProviderEntity savedEntity = save(entity);
            if (savedEntity == null) {
                throw new RuntimeException("update provider failed");
            }
            return convertToResponse(savedEntity);
        } else {
            throw new RuntimeException("provider not found");
        }
    }

    @Override
    public LlmProviderEntity save(LlmProviderEntity entity) {
        try {
            return doSave(entity);
        } catch (ObjectOptimisticLockingFailureException e) {
            return handleOptimisticLockingFailureException(e, entity);
        }
    }

    @Override
    protected LlmProviderEntity doSave(LlmProviderEntity entity) {
        return llmProviderRepository.save(entity);
    }

    @Override
    public LlmProviderEntity handleOptimisticLockingFailureException(ObjectOptimisticLockingFailureException e, LlmProviderEntity entity) {
        try {
            Optional<LlmProviderEntity> latest = llmProviderRepository.findByUid(entity.getUid());
            if (latest.isPresent()) {
                LlmProviderEntity latestEntity = latest.get();
                // 合并需要保留的数据
                // 根据业务需求合并实体
                return llmProviderRepository.save(latestEntity);
            }
        } catch (Exception ex) {
            throw new RuntimeException("无法处理乐观锁冲突: " + ex.getMessage(), ex);
        }
        return null;
    }

    @CacheEvict(value = "provider", allEntries = true, beforeInvocation = true)
    @Override
    public void deleteByUid(String uid) {
        Optional<LlmProviderEntity> optional = llmProviderRepository.findByUid(uid);
        if (optional.isPresent()) {
            optional.get().setDeleted(true);
            save(optional.get());
            // repository.delete(optional.get());
        } else {
            throw new RuntimeException("provider not found");
        }
    }

    @Override
    public void delete(LlmProviderRequest entity) {
        deleteByUid(entity.getUid());
    }

    /**
     * 归一 apiStyle。
     *
     * <ul>
     * <li>request 未提交（null/blank）：create 时归一为 {@code CHAT_COMPLETIONS}；update 时沿用
     * {@code previousApiStyle}（旧客户端不应隐式关闭 Responses），previous 也为空时回落默认。</li>
     * <li>提交值必须是合法枚举名（大小写不敏感），否则抛出 {@link IllegalArgumentException}。</li>
     * <li>{@code RESPONSES} 对所有 provider 类型开放：是否真正支持由端点决定（admin 端有明确提示），
     * 不在持久层按类型拦截。各 provider service 在 {@code apiStyle=RESPONSES} 时分流到 Responses 链路，
     * 未实现 Responses 分流的 service 会明确拒绝，而不是静默改发 Chat Completions。</li>
     * </ul>
     *
     * @param requested       request 中的原始 apiStyle，可为 null
     * @param providerType    归一后的 provider type（当前仅用于日志/可读性，不再参与校验）
     * @param previousApiStyle update 前数据库中的 apiStyle；create 传 null
     * @return 归一后的 apiStyle 枚举名
     * @throws IllegalArgumentException 枚举非法
     */
    static String resolveApiStyle(String requested, String providerType, String previousApiStyle) {
        LlmProviderApiStyleEnum style;
        if (!StringUtils.hasText(requested)) {
            style = StringUtils.hasText(previousApiStyle)
                    ? LlmProviderApiStyleEnum.of(previousApiStyle)
                    : LlmProviderApiStyleEnum.CHAT_COMPLETIONS;
        } else {
            style = LlmProviderApiStyleEnum.of(requested);
        }
        return style.name();
    }

    @Override
    public LlmProviderResponse convertToResponse(LlmProviderEntity entity) {
        return modelMapper.map(entity, LlmProviderResponse.class);
    }

    public LlmProviderConfigDefault getLlmProviderConfigDefault() {
        return LlmConfigUtils.getLlmProviderConfigDefault(environment);
    }

    
}
