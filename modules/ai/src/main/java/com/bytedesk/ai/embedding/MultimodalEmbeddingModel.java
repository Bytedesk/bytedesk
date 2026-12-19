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

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.util.Assert;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;

/**
 * 多模态向量能力（规划 §4.3）。文本走 Spring AI {@link EmbeddingModel}，图片按单对象独立调用。
 *
 * <p>实现必须保证：返回向量有限、非空、长度与配置维度一致；批量文本与输入顺序/数量一致；
 * 不静默降级为文本向量。本接口不负责媒体读取或授权，图片内容由调用方从受授权的存储读出后传入。</p>
 */
public interface MultimodalEmbeddingModel extends EmbeddingModel {

    /** 已授权读取的图片内容；只接受经校验的图片 MIME 与字节数组，不接受任意 URL。 */
    record ImageInput(MimeType mimeType, byte[] data) {

        public ImageInput {
            Assert.notNull(mimeType, "mimeType must not be null");
            Assert.isTrue(data != null && data.length > 0, "image data must not be empty");
        }

        public static ImageInput of(String mimeType, byte[] data) {
            return new ImageInput(MimeTypeUtils.parseMimeType(mimeType), data);
        }
    }

    /** 对单张图片生成一个稠密向量。 */
    float[] embedImage(ImageInput input);

    /**
     * 对已授权图片与可选文本做组合查询向量。仅在模型经能力验证支持融合时实现；
     * 不支持时抛出 {@link UnsupportedOperationException}，由调用方显式拒绝，不自动拆分或拼接 URL。
     */
    default float[] embedImageQuery(ImageInput image, String text) {
        throw new UnsupportedOperationException("image + text queries are not supported by this model");
    }

    /** 调用方可据以判定组合查询是否可用。 */
    default boolean supportsImageTextQuery() {
        return false;
    }

    /** provider 稳定标识，小写。 */
    String provider();

    /** 当前生效向量空间标识；不同标识的数据不得写入同一索引。 */
    VectorSpaceId vectorSpaceId();

    /** 向量空间标识：provider / model / 维度 + 影响语义的参数。 */
    record VectorSpaceId(String provider, String model, int dimensions, String spaceTag) {
    }

    /** 上游返回的向量不满足契约（空、维度不符、NaN/Infinity、数量或顺序不符）。 */
    class InvalidVectorException extends IllegalStateException {

        private static final long serialVersionUID = 1L;

        public InvalidVectorException(String message) {
            super(message);
        }
    }
}
