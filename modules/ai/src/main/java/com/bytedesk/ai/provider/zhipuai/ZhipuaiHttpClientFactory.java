package com.bytedesk.ai.provider.zhipuai;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.AbstractBufferingClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import okhttp3.ConnectionPool;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Shared transport for chat and embedding REST clients. OkHttp preserves the timeout
 * and idle-pool settings previously applied to the SDK client.
 */
@Slf4j
@Component
public class ZhipuaiHttpClientFactory {

    private final RestClient.Builder restClientBuilder;
    private final AcceptEncodingIdentityRestClientCustomizer identityCustomizer;
    private final OkHttpClient client;
    private final ClientHttpRequestFactory requestFactory;
    private final ConcurrentMap<Thread, Call> activeCalls = new ConcurrentHashMap<>();

    public ZhipuaiHttpClientFactory(ZhipuaiConfig config, RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer identityCustomizer) {
        this.restClientBuilder = restClientBuilder;
        this.identityCustomizer = identityCustomizer;
        long minimumTimeout = (long) config.getConnectionTimeout() + config.getReadTimeout()
                + config.getWriteTimeout() + 5;
        long requestTimeout = Math.max(config.getRequestTimeout(), minimumTimeout);
        if (config.getRequestTimeout() > 0 && config.getRequestTimeout() < minimumTimeout) {
            log.warn("Configured Zhipuai request timeout {}s is below the minimum {}s; using {}s",
                    config.getRequestTimeout(), minimumTimeout, requestTimeout);
        }
        this.client = new OkHttpClient.Builder()
                .callTimeout(requestTimeout, TimeUnit.SECONDS)
                .connectTimeout(config.getConnectionTimeout(), TimeUnit.SECONDS)
                .readTimeout(config.getReadTimeout(), TimeUnit.SECONDS)
                .writeTimeout(config.getWriteTimeout(), TimeUnit.SECONDS)
                .connectionPool(new ConnectionPool(config.getMaxIdleConnections(),
                        config.getKeepAliveDuration(), TimeUnit.SECONDS))
                .build();
        this.requestFactory = (uri, method) -> new OkHttpRequest(client, activeCalls, uri, method);
    }

    public RestClient.Builder builder(String baseUrl) {
        RestClient.Builder builder = restClientBuilder.clone().requestFactory(requestFactory);
        identityCustomizer.customizeForBaseUrl(builder, ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl));
        return builder;
    }

    public void cancel(Thread thread) {
        Call call = activeCalls.get(thread);
        if (call != null) {
            call.cancel();
        }
    }

    @PreDestroy
    public void close() {
        client.connectionPool().evictAll();
        client.dispatcher().executorService().shutdown();
    }

    private static final class OkHttpRequest extends AbstractBufferingClientHttpRequest {

        private final OkHttpClient client;
        private final ConcurrentMap<Thread, Call> activeCalls;
        private final URI uri;
        private final HttpMethod method;

        private OkHttpRequest(OkHttpClient client, ConcurrentMap<Thread, Call> activeCalls, URI uri, HttpMethod method) {
            this.client = client;
            this.activeCalls = activeCalls;
            this.uri = uri;
            this.method = method;
        }

        @Override
        public HttpMethod getMethod() {
            return method;
        }

        @Override
        public URI getURI() {
            return uri;
        }

        @Override
        protected ClientHttpResponse executeInternal(HttpHeaders headers, byte[] body) throws IOException {
            Request.Builder builder = new Request.Builder().url(uri.toURL());
            headers.forEach((name, values) -> values.forEach(value -> builder.addHeader(name, value)));
            RequestBody requestBody = method == HttpMethod.GET || method == HttpMethod.HEAD
                    ? null : RequestBody.create(body);
            Call call = client.newCall(builder.method(method.name(), requestBody).build());
            Thread thread = Thread.currentThread();
            activeCalls.put(thread, call);
            if (thread.isInterrupted()) {
                call.cancel();
            }
            try {
                return new OkHttpResponse(call.execute(), activeCalls, thread, call);
            } catch (IOException | RuntimeException e) {
                activeCalls.remove(thread, call);
                throw e;
            }
        }
    }

    private static final class OkHttpResponse implements ClientHttpResponse {

        private final Response response;
        private final ConcurrentMap<Thread, Call> activeCalls;
        private final Thread thread;
        private final Call call;
        private final HttpHeaders headers = new HttpHeaders();

        private OkHttpResponse(Response response, ConcurrentMap<Thread, Call> activeCalls, Thread thread, Call call) {
            this.response = response;
            this.activeCalls = activeCalls;
            this.thread = thread;
            this.call = call;
            response.headers().toMultimap().forEach((name, values) -> values.forEach(value -> headers.add(name, value)));
        }

        @Override
        public HttpStatusCode getStatusCode() {
            return HttpStatusCode.valueOf(response.code());
        }

        @Override
        public String getStatusText() {
            return response.message();
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }

        @Override
        public InputStream getBody() {
            return response.body().byteStream();
        }

        @Override
        public void close() {
            try {
                response.close();
            } finally {
                activeCalls.remove(thread, call);
            }
        }
    }
}
