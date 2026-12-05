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
package com.bytedesk.ai.provider.volcengine.file;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟 Files API 文件对象
 *
 * <p>对应 {@code FileObject}。文件上传后 {@link #status} 为 {@code processing}，
 * 处理完成变为 {@code active} 后才可用于模型调用；{@code failed} 时附带 {@link #error}。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/upload-files-api</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark file object")
public class ArkFileObject {

    /** 对象类型，固定 {@code file} */
    private String object;

    /** 文件 ID，形如 file-20251018114827-6zgrb */
    private String id;

    /** 文件用途：user_data / agent / voice */
    private String purpose;

    /** 音色注册模型 ID（仅 purpose=voice 时返回） */
    private String model;

    /** 文件描述（可编辑） */
    private String description;

    /** 文件名 */
    private String filename;

    /** 文件大小（字节） */
    private Long bytes;

    /** MIME 类型 */
    @JsonProperty("mime_type")
    private String mimeType;

    /** 创建时间（Unix 秒） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 过期时间（Unix 秒；-1 表示永久有效） */
    @JsonProperty("expire_at")
    private Long expireAt;

    /** 状态：active / processing / failed */
    private String status;

    /** 下载地址（purpose=agent 时默认返回；有效期独立于 expire_at） */
    @JsonProperty("download_url")
    private String downloadUrl;

    /** TOS 存储位置（上传到自有 TOS 时返回） */
    private TosLocation tos;

    /** 预处理配置（视频抽帧） */
    @JsonProperty("preprocess_configs")
    private PreprocessConfigs preprocessConfigs;

    /** 失败原因 */
    private FileError error;

    /** 是否已处理完成、可供模型使用 */
    public boolean isActive() {
        return "active".equals(status);
    }

    /** TOS 存储位置 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TosLocation {

        /** 桶名 */
        private String bucket;

        /** 对象键 */
        @JsonProperty("object_key")
        private String objectKey;
    }

    /** 预处理配置 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PreprocessConfigs {

        /** 视频抽帧配置 */
        private Video video;
    }

    /** 视频抽帧配置 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Video {

        /** 抽帧频率（帧/秒），[0.2, 5] */
        private Double fps;

        /** 抽帧模型 */
        private String model;
    }

    /** 文件处理失败原因 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FileError {

        /** 错误码 */
        private String code;

        /** 错误信息 */
        private String message;
    }

    /**
     * 文件列表（分页）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Volcengine Ark file list page")
    public static class FilePage {

        /** 对象类型，固定 {@code list} */
        private String object;

        /** 文件列表 */
        private List<ArkFileObject> data;

        /** 当前页首项 id */
        @JsonProperty("first_id")
        private String firstId;

        /** 当前页末项 id（作为下一页 after 游标） */
        @JsonProperty("last_id")
        private String lastId;

        /** 是否还有更多页 */
        @JsonProperty("has_more")
        private Boolean hasMore;
    }

    /**
     * 删除结果
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Volcengine Ark file delete result")
    public static class Deleted {

        /** 对象类型，固定 {@code file} */
        private String object;

        /** 被删除的文件 ID */
        private String id;

        /** 是否删除成功 */
        private Boolean deleted;
    }
}
