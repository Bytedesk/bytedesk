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

import java.util.Map;

import com.volcengine.ark.runtime.models.file.FileObject;

import io.reactivex.Single;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.http.HeaderMap;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;

/**
 * 方舟 Files API 上传接口：补齐官方 SDK {@code ArkApi.uploadFile} 缺失的顶层 {@code model} part。
 *
 * <p>ark-runtime 0.20.0 的 {@code ArkApi.uploadFile} 第 6 个参数绑定的是
 * {@code preprocess_configs[video][model]}，无法发送 {@code purpose=voice} 时必填的顶层 {@code model}
 * （音色注册模型），故此处按官方文档单独声明该 part；其余 part 与 SDK 保持一致。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/upload-files-api</p>
 */
public interface ArkFileApi {

    @Multipart
    @POST("/api/v3/files")
    Single<FileObject> uploadFile(@Part MultipartBody.Part file,
                                  @Part("purpose") RequestBody purpose,
                                  @Part("model") RequestBody model,
                                  @Part("expire_at") RequestBody expireAt,
                                  @Part("url") RequestBody url,
                                  @Part("preprocess_configs[video][fps]") RequestBody fps,
                                  @Part("preprocess_configs[video][model]") RequestBody fpsModel,
                                  @Part("tos[bucket]") RequestBody tosBucket,
                                  @Part("tos[prefix]") RequestBody tosPrefix,
                                  @HeaderMap Map<String, String> customHeaders);
}
