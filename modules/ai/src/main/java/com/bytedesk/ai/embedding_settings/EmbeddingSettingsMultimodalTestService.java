/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 09:50:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.embedding_settings;

import org.springframework.stereotype.Service;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;

import lombok.RequiredArgsConstructor;

/**
 * 用后台所选的 MULTIMODAL 配置做连通性测试。与索引写入/检索共用同一模型工厂，避免测试与实际运行不一致。
 *
 * <p>只测文本输入；图片输入测试需先完成授权图片读取与传输方式验证（规划 §5.2），暂不开放。</p>
 */
@Service
@RequiredArgsConstructor
public class EmbeddingSettingsMultimodalTestService {

    private static final String TEST_TEXT = "embedding connectivity test";

    private final MultimodalEmbeddingModelFactory modelFactory;

    /** 返回实际向量维度；任何失败抛出异常，由调用方转为脱敏后的失败结果。 */
    public int test(EmbeddingSettingsEntity settings) {
        MultimodalEmbeddingModel model = modelFactory.create(settings);
        float[] vector = model.embed(TEST_TEXT);
        if (vector.length != model.dimensions()) {
            throw new IllegalStateException("Provider embedding dimension does not match configured dimensions");
        }
        return vector.length;
    }
}
