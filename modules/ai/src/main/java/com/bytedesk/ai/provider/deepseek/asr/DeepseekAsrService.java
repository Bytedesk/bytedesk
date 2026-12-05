/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.asr;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 语音识别（ASR）REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/asr/
 * https://api-docs.deepseek.com/zh-cn/guides/asr
 *
 * <pre>
 * POST {base-url}/v1/tools/asr   multipart/form-data（仅 file 字段）
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 整段音频一次上传、一次返回完整转写，不支持流式。官方限制：16 位 PCM WAV（8k~48k）或 Ogg Opus，
 * 单声道 / 双声道（双声道只识别左声道），≤8 MiB，≤120 秒，上传 ≤10 分钟。语种自动识别，无参数。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekAsrService {

    static final String ASR_PATH = "/v1/tools/asr";

    /** 官方：文件最大 8 MiB */
    public static final long MAX_FILE_SIZE = 8L * 1024 * 1024;

    /** 官方：音频最长 120 秒 */
    public static final long MAX_DURATION_SECONDS = 120L;

    /** 官方支持的 WAV 采样率 */
    public static final Set<Integer> WAV_SAMPLE_RATES = Set.of(8000, 16000, 22050, 24000, 32000, 44100, 48000);

    /** 按扩展名判断的允许类型；格式最终由文件内容判断 */
    public static final Set<String> ALLOWED_EXTENSIONS = Set.of("wav", "opus", "ogg");

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 识别音频为文本。
     *
     * @param file        音频资源（16 位 PCM WAV 或 Ogg Opus，≤8 MiB，≤120 s）
     * @param filename    文件名，用于推断类型与透传
     * @param providerUid 可选
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游 400 格式错误 / 408 上传超时 / 413 过大
     */
    public DeepseekAsrResponse recognize(Resource file, String filename, String providerUid) {
        validate(file, filename);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM)
                .filename(StringUtils.hasText(filename) ? filename : "audio.wav");

        String raw = restClient.post()
                .uri(ASR_PATH)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(builder.build())
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 按官方文档约束校验。
     * https://api-docs.deepseek.com/zh-cn/guides/asr
     */
    static void validate(Resource file, String filename) {
        Assert.notNull(file, "file must not be null");
        try {
            long size = file.contentLength();
            Assert.isTrue(size > 0, "file must not be empty");
            Assert.isTrue(size <= MAX_FILE_SIZE, "file must not exceed 8 MiB");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        String extension = extension(filename);
        Assert.isTrue(ALLOWED_EXTENSIONS.contains(extension),
                "file must be one of " + ALLOWED_EXTENSIONS + ", got: " + extension);
        if ("wav".equals(extension)) {
            validateWav(file, filename);
        }
    }

    /**
     * 解析 WAV 头校验：RIFF/WAVE 标识、16 位 PCM、受支持采样率、时长 ≤120 s。
     * 头部不完整或非 PCM 编码交给上游判断，这里只拦截能确定违规的情况。
     */
    private static void validateWav(Resource file, String filename) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(44);
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        if (header.length < 44) {
            throw new IllegalArgumentException("wav file is truncated: expected a 44-byte RIFF/WAVE header in "
                    + filename);
        }
        boolean riff = header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F';
        boolean wave = header[8] == 'W' && header[9] == 'A' && header[10] == 'V' && header[11] == 'E';
        if (!riff || !wave) {
            throw new IllegalArgumentException("wav file must be a RIFF/WAVE container: " + filename);
        }
        int audioFormat = littleEndian16(header, 20);
        int channels = littleEndian16(header, 22);
        int sampleRate = littleEndian32(header, 24);
        int bitsPerSample = littleEndian16(header, 34);
        if (audioFormat != 1) {
            throw new IllegalArgumentException("wav must be 16-bit PCM (audioFormat=1), got audioFormat=" + audioFormat);
        }
        if (bitsPerSample != 16) {
            throw new IllegalArgumentException("wav must be 16-bit PCM, got " + bitsPerSample + " bits per sample");
        }
        Assert.isTrue(channels == 1 || channels == 2, "wav must be mono or stereo");
        Assert.isTrue(WAV_SAMPLE_RATES.contains(sampleRate),
                "wav sample rate must be one of " + WAV_SAMPLE_RATES + ", got " + sampleRate);
        long dataBytes = littleEndian32(header, 40) & 0xFFFFFFFFL;
        long bytesPerSecond = (long) sampleRate * channels * bitsPerSample / 8;
        if (bytesPerSecond > 0) {
            long durationSeconds = dataBytes / bytesPerSecond;
            Assert.isTrue(durationSeconds <= MAX_DURATION_SECONDS,
                    "audio must not exceed 120 seconds, got " + durationSeconds + "s");
        }
    }

    private static int littleEndian16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static int littleEndian32(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8) | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24);
    }

    private static String extension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1 ? "" : filename.substring(dot + 1).toLowerCase();
    }

    private DeepseekAsrResponse parse(String raw) {
        try {
            DeepseekAsrResponse response = objectMapper.readValue(raw, DeepseekAsrResponse.class);
            log.debug("DeepSeek ASR response: requestId={}, durationMs={}",
                    response.getRequestId(), response.getDurationMs());
            return response;
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek ASR response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek ASR response", e);
        }
    }
}
