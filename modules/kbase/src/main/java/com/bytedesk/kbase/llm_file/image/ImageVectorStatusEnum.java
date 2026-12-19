/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.kbase.llm_file.image;

/**
 * 知识库独立图片的向量索引任务（规划 §5.1）。
 *
 * <p>一张图片在<b>每个向量空间</b>下最多一条任务；状态独立于 OCR（企业版）和文本 chunk。
 * 只有确认写入目标索引后才置 {@link #SUCCESS}；{@link #ERROR} 必须附带可重试原因。</p>
 */
public enum ImageVectorStatusEnum {
    /** 已创建任务，尚未调用上游 */
    NEW,
    /** 正在向量化 / 写入 */
    PROCESSING,
    /** 已确认写入目标向量空间 */
    SUCCESS,
    /** 失败，保留 errorMessage，可重试 */
    ERROR,
    /** 文件或知识库已删除/禁用，任务作废，不复活 */
    CANCELLED;

    public static ImageVectorStatusEnum fromValue(String value) {
        if (value == null) {
            return NEW;
        }
        for (ImageVectorStatusEnum status : values()) {
            if (status.name().equalsIgnoreCase(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("No enum constant with value: " + value);
    }

    /** 终态：SUCCESS 不再重跑；ERROR 可重试回 NEW；CANCELLED 永不重跑。 */
    public boolean isTerminal() {
        return this == SUCCESS || this == CANCELLED;
    }
}
