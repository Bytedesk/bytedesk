/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tts;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 语音合成（TTS）REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/tts/
 * https://api-docs.deepseek.com/zh-cn/guides/tts
 *
 * <pre>
 * POST {base-url}/v1/tools/tts
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 上游以<b>流</b>的形式边合成边返回音频（单次最长 30 分钟），默认 {@code audio/wav}；
 * {@code format=pcm} 时返回 24 kHz / 16 bit 有符号 / 单声道裸 PCM（{@code audio/pcm}）。
 * 本服务通过 {@code exchange()} 直接持有上游响应体并以 {@link AudioStream} 交给调用方，
 * <b>不在内存中聚合</b>；调用方用完必须 {@link AudioStream#close()}。
 * 上游失败时返回 JSON 错误体而非音频，这里按 {@code Content-Type} 判断并抛出 {@link DeepseekApiException}。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekTtsService {

    static final String TTS_PATH = "/v1/tools/tts";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 已打开的上游音频流。{@code contentType} 透传上游（{@code audio/wav} / {@code audio/pcm}），
     * {@code sampleRate} 对 pcm 固定 24000，wav 由调用方按需解析。
     */
    @Getter
    public static final class AudioStream implements AutoCloseable {

        private final InputStream body;

        private final MediaType contentType;

        private final int sampleRate;

        private final Runnable onClose;

        AudioStream(InputStream body, MediaType contentType, int sampleRate, Runnable onClose) {
            this.body = body;
            this.contentType = contentType;
            this.sampleRate = sampleRate;
            this.onClose = onClose;
        }

        @Override
        public void close() {
            try {
                body.close();
            } catch (IOException e) {
                log.debug("Error closing DeepSeek TTS stream", e);
            }
            if (onClose != null) {
                onClose.run();
            }
        }
    }

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 打开一条合成音频流。
     *
     * @param request 合成请求，{@code text} 必填
     * @param providerUid 可选
     * @return 已打开的音频流，调用方负责关闭
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游返回非 2xx 或错误 JSON 体
     */
    public AudioStream synthesize(DeepseekTtsRequest request, String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);
        String body = write(request);

        return restClient.post()
                .uri(TTS_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.ALL)
                .body(body)
                .exchange((httpRequest, httpResponse) -> {
                    MediaType contentType = httpResponse.getHeaders().getContentType();
                    // exchange() 先于工厂的 defaultStatusHandler 执行：非 2xx 或 2xx 但返回 JSON 错误体时，
                    // 统一解析为 DeepseekApiException（保留上游真实状态码；2xx+JSON 视为 400）
                    boolean jsonBody = contentType != null
                            && MediaType.APPLICATION_JSON.isCompatibleWith(contentType);
                    if (httpResponse.getStatusCode().isError() || jsonBody) {
                        int status = httpResponse.getStatusCode().isError()
                                ? httpResponse.getStatusCode().value()
                                : org.springframework.http.HttpStatus.BAD_REQUEST.value();
                        String raw = new String(httpResponse.getBody().readAllBytes(),
                                java.nio.charset.StandardCharsets.UTF_8);
                        httpResponse.close();
                        throw DeepseekRestClientFactory.toApiException(status, raw);
                    }
                    boolean pcm = DeepseekTtsRequest.FORMAT_PCM.equalsIgnoreCase(request.getFormat());
                    return new AudioStream(httpResponse.getBody(),
                            contentType != null ? contentType : MediaType.APPLICATION_OCTET_STREAM,
                            pcm ? DeepseekTtsRequest.PCM_SAMPLE_RATE : 0,
                            httpResponse::close);
                });
    }

    /**
     * 按官方文档约束校验。
     * https://api-docs.deepseek.com/zh-cn/guides/tts
     */
    static void validate(DeepseekTtsRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getText(), "text must not be blank");
        if (StringUtils.hasText(request.getVoiceId())) {
            Assert.isTrue(DeepseekTtsRequest.VOICE_STELLA.equals(request.getVoiceId())
                    || DeepseekTtsRequest.VOICE_TIDE.equals(request.getVoiceId()),
                    "voice_id must be stella or tide");
        }
        if (StringUtils.hasText(request.getFormat())) {
            Assert.isTrue(DeepseekTtsRequest.FORMAT_WAV.equalsIgnoreCase(request.getFormat())
                    || DeepseekTtsRequest.FORMAT_PCM.equalsIgnoreCase(request.getFormat()),
                    "format must be wav or pcm");
        }
    }

    private String write(Object value) {
        try {
            String json = objectMapper.writeValueAsString(value);
            Assert.isTrue(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                    <= DeepseekTtsRequest.MAX_BODY_BYTES, "request body must not exceed 64 KiB");
            return json;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek TTS request", e);
        }
    }
}
