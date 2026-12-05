package com.bytedesk.kbase.llm_webpage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;

import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.util.Timeout;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.core.utils.OutboundUrlPolicy;

import jakarta.annotation.PreDestroy;

@Component
public class WebpageContentFetcher {

    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    private static final int DEFAULT_TIMEOUT_MILLIS = 10000;
    private static final int MAX_TIMEOUT_MILLIS = 30000;
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; BytedeskBot/1.0; +https://www.bytedesk.com/bot)";

    private final CloseableHttpClient httpClient;

    public WebpageContentFetcher() {
        var connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(5))
                .build();
        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new DnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        return OutboundUrlPolicy.resolvePublicAddresses(host);
                    }

                    @Override
                    public String resolveCanonicalHostname(String host) {
                        return host;
                    }
                })
                .setDefaultConnectionConfig(connectionConfig)
                .build();
        var requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(5))
                .setResponseTimeout(Timeout.ofSeconds(10))
                .setRedirectsEnabled(false)
                .build();
        this.httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableRedirectHandling()
                .build();
    }

    public Document fetch(String value) throws IOException {
        return fetch(value, DEFAULT_TIMEOUT_MILLIS, USER_AGENT);
    }

    public Document fetch(String value, int timeoutMillis, String userAgent) throws IOException {
        URI uri = OutboundUrlPolicy.validateUrl(value);
        int effectiveTimeout = timeoutMillis <= 0
                ? DEFAULT_TIMEOUT_MILLIS
                : Math.min(timeoutMillis, MAX_TIMEOUT_MILLIS);

        for (int redirects = 0; ; redirects++) {
            var request = new org.apache.hc.client5.http.classic.methods.HttpGet(uri);
            request.setHeader(HttpHeaders.USER_AGENT, StringUtils.hasText(userAgent) ? userAgent : USER_AGENT);
            request.setConfig(RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.ofSeconds(5))
                    .setResponseTimeout(Timeout.ofMilliseconds(effectiveTimeout))
                    .setRedirectsEnabled(false)
                    .build());
            FetchResponse response = httpClient.execute(request, result -> {
                int status = result.getCode();
                if (isRedirect(status)) {
                    var location = result.getFirstHeader(HttpHeaders.LOCATION);
                    return new FetchResponse(status, location == null ? null : location.getValue(), null, null);
                }
                if (status < 200 || status >= 300) {
                    throw new IOException("Unexpected HTTP status: " + status);
                }

                HttpEntity entity = result.getEntity();
                if (entity == null) {
                    return new FetchResponse(status, null, new byte[0], null);
                }

                try (InputStream input = entity.getContent()) {
                    byte[] body = input.readNBytes(MAX_RESPONSE_BYTES + 1);
                    if (body.length > MAX_RESPONSE_BYTES) {
                        throw new IOException("Webpage response exceeds the size limit");
                    }
                    return new FetchResponse(status, null, body, getCharsetName(entity));
                }
            });

            if (!isRedirect(response.status())) {
                return Jsoup.parse(new ByteArrayInputStream(response.body()), response.charset(), uri.toString());
            }
            if (redirects >= MAX_REDIRECTS || response.location() == null) {
                throw new IOException("Invalid or excessive redirects");
            }

            try {
                uri = OutboundUrlPolicy.validateUrl(uri.resolve(response.location()).toString());
            } catch (IllegalArgumentException e) {
                throw new IOException("Redirect target is not allowed", e);
            }
        }
    }

    @PreDestroy
    public void close() throws IOException {
        httpClient.close();
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static String getCharsetName(HttpEntity entity) throws IOException {
        String contentType = entity.getContentType();
        if (contentType == null) {
            return null;
        }

        try {
            Charset charset = ContentType.parse(contentType).getCharset();
            return charset == null ? StandardCharsets.UTF_8.name() : charset.name();
        } catch (UnsupportedCharsetException e) {
            throw new IOException("Unsupported response charset", e);
        }
    }

    private record FetchResponse(int status, String location, byte[] body, String charset) {
    }
}
