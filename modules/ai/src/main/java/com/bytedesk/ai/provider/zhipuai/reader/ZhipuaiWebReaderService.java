package com.bytedesk.ai.provider.zhipuai.reader;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;

@Service
public class ZhipuaiWebReaderService {

    private final RestClient restClient;
    private final String apiKey;

    public ZhipuaiWebReaderService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiWebReaderResponse read(String url) {
        return read(new ZhipuaiWebReaderRequest(url, null, null, null, null, null, null, null, null));
    }

    public ZhipuaiWebReaderResponse read(ZhipuaiWebReaderRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.url(), "url must not be blank");
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
        ZhipuaiWebReaderResponse response = restClient.post().uri("reader")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(ZhipuaiWebReaderResponse.class);
        if (response == null) {
            throw new IllegalStateException("Zhipuai web reader returned an empty response");
        }
        return response;
    }
}
