/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.tokenization;

import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.AbstractArkApiService;
import com.bytedesk.ai.provider.volcengine.ArkServiceFactory;
import com.bytedesk.ai.provider.volcengine.tokenization.ArkTokenizationResult.Item;
import com.volcengine.ark.runtime.models.tokenization.TokenizationInput;
import com.volcengine.ark.runtime.models.tokenization.TokenizationRequest;
import com.volcengine.ark.runtime.models.tokenization.TokenizationResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟分词 API 服务：{@code POST /api/v3/tokenization}
 *
 * <p>仅支持文本输入（字符串或字符串列表），返回每个 token 的 id 与字符偏移区间。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/tokenization-api</p>
 */
@Slf4j
@Service
public class ArkTokenizationService extends AbstractArkApiService {

    public ArkTokenizationService(
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        super(baseUrl, apiKey);
    }

    /** 对单条文本分词。 */
    public ArkTokenizationResult tokenize(String model, String text) {
        Assert.hasText(text, "text must not be blank");
        return tokenize(model, List.of(text), null);
    }

    /**
     * 对多条文本分词。
     *
     * @param model 模型 ID 或推理接入点 ID
     * @param texts 文本列表（至少 1 条，且不能含空白项）
     * @param user  最终用户标识（可选，服务端当前不使用）
     */
    public ArkTokenizationResult tokenize(String model, List<String> texts, String user) {
        Assert.hasText(model, "model must not be blank");
        Assert.notNull(texts, "texts must not be null");
        Assert.isTrue(!texts.isEmpty(), "texts must not be empty");
        for (int i = 0; i < texts.size(); i++) {
            Assert.hasText(texts.get(i), "texts[" + i + "] must not be blank");
        }
        requireAvailable();

        TokenizationRequest request = new TokenizationRequest();
        request.setModel(Objects.requireNonNull(model));
        request.setText(Objects.requireNonNull(TokenizationInput.ofList(texts)));
        if (StringUtils.hasText(user)) {
            request.setUser(user);
        }
        TokenizationResponse response = ArkServiceFactory.execute(arkApi.createTokenization(request, model, headers(null)));
        return toResult(response);
    }

    static ArkTokenizationResult toResult(TokenizationResponse r) {
        Assert.notNull(r, "tokenization response must not be null");
        ArkTokenizationResult result = new ArkTokenizationResult();
        result.setId(r.getId());
        // SDK 单值枚举与官方 "list" 值不一致（已由 platformObjectMapper 放宽），此处按官方规范固定
        result.setObject("list");
        result.setCreated(r.getCreated());
        result.setModel(r.getModel());
        if (r.getData() != null) {
            result.setData(r.getData().stream().map(t -> {
                Item item = new Item();
                item.setIndex(t.getIndex());
                item.setObject(t.getObject() != null ? t.getObject().getValue() : "tokenization");
                item.setTotalTokens(t.getTotalTokens());
                item.setTokenIds(t.getTokenIds());
                item.setOffsetMapping(t.getOffsetMapping());
                return item;
            }).toList());
        }
        return result;
    }
}
