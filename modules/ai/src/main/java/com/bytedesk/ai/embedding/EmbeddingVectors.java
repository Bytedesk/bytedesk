/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.embedding;

import java.util.ArrayList;
import java.util.List;

import org.springframework.util.Assert;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.InvalidVectorException;
import com.fasterxml.jackson.databind.JsonNode;

/** 上游向量校验：有限、非空、维度一致。 */
public final class EmbeddingVectors {

    private EmbeddingVectors() {
    }

    /** 解析上游 JSON 数组；非数组、非数值节点、null 均视为异常响应。 */
    public static float[] requireValid(JsonNode node, int expectedDimensions, String source) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            throw new InvalidVectorException(source + " returned an empty or non-array embedding");
        }
        List<Float> values = new ArrayList<>(node.size());
        for (JsonNode item : node) {
            if (item == null || !item.isNumber()) {
                throw new InvalidVectorException(source + " returned a non-numeric embedding value");
            }
            values.add(item.floatValue());
        }
        return requireValid(values, expectedDimensions, source);
    }

    public static float[] requireValid(List<? extends Number> values, int expectedDimensions, String source) {
        Assert.notNull(values, "embedding values must not be null");
        if (values.isEmpty()) {
            throw new InvalidVectorException(source + " returned an empty embedding");
        }
        if (values.size() != expectedDimensions) {
            throw new InvalidVectorException(source + " returned dimension " + values.size()
                    + " but " + expectedDimensions + " was configured");
        }
        float[] vector = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            Number value = values.get(i);
            if (value == null) {
                throw new InvalidVectorException(source + " returned a null embedding value at index " + i);
            }
            float component = value.floatValue();
            if (!Float.isFinite(component)) {
                throw new InvalidVectorException(source + " returned a non-finite embedding value at index " + i);
            }
            vector[i] = component;
        }
        return vector;
    }

    public static float[] requireValid(float[] values, int expectedDimensions, String source) {
        if (values == null || values.length == 0) {
            throw new InvalidVectorException(source + " returned an empty embedding");
        }
        List<Float> boxed = new ArrayList<>(values.length);
        for (float value : values) {
            boxed.add(value);
        }
        return requireValid(boxed, expectedDimensions, source);
    }
}
