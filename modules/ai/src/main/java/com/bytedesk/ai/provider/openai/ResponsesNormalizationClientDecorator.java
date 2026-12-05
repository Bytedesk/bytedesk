/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 12:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.openai;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;
import com.openai.core.RequestOptions;
import com.openai.core.http.AsyncStreamResponse;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseStreamEvent;
import com.openai.models.responses.StructuredResponseCreateParams;
import com.openai.services.async.ResponseServiceAsync;
import com.openai.services.blocking.ResponseService;

/**
 * 给 OpenAI SDK client 套一层 {@code responses()} 服务装饰：在终态 {@code Response} 到达
 * Spring AI 之前补齐缺失的 {@code output_text.annotations}
 * （见 {@link ResponsesOutputNormalizer}）。
 *
 * <p>
 * 只拦截 {@code responses()} 一个入口，其余方法原样委托给真实 client，因此 {@code close()}、
 * {@code models()}、{@code chat()} 等行为不受影响。实现用 {@link Proxy} 动态代理接口，
 * 避免手写上百个委托方法，也不依赖 SDK 内部类。
 * </p>
 *
 * <p>
 * {@code OpenAIClient}/{@code OpenAIClientAsync} 都是接口；{@code ResponseService} /
 * {@code ResponseServiceAsync} 亦是。流式只装饰双参
 * {@code createStreaming(params, requestOptions)}——Spring AI 2.1.0 唯一调用的重载；
 * 同步只装饰双参 {@code create(params, requestOptions)}，其余重载经默认方法转发到它。
 * </p>
 *
 * @author bytedesk.com
 */
final class ResponsesNormalizationClientDecorator {

    private ResponsesNormalizationClientDecorator() {
    }

    /** 装饰同步 client：{@code create} 返回的 {@code Response} 补齐 annotations。 */
    static OpenAIClient decorate(OpenAIClient delegate) {
        return (OpenAIClient) Proxy.newProxyInstance(
                OpenAIClient.class.getClassLoader(),
                new Class<?>[] { OpenAIClient.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("responses") && isEmptyArgs(args)) {
                        return decorateBlocking(delegate.responses());
                    }
                    return invoke(delegate, method, args);
                });
    }

    /** 装饰异步 client：{@code createStreaming} 的终态事件补齐 annotations。 */
    static OpenAIClientAsync decorate(OpenAIClientAsync delegate) {
        return (OpenAIClientAsync) Proxy.newProxyInstance(
                OpenAIClientAsync.class.getClassLoader(),
                new Class<?>[] { OpenAIClientAsync.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("responses") && isEmptyArgs(args)) {
                        return decorateAsync(delegate.responses());
                    }
                    return invoke(delegate, method, args);
                });
    }

    private static boolean isEmptyArgs(Object[] args) {
        return args == null || args.length == 0;
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    // ---------- blocking ----------

    private static ResponseService decorateBlocking(ResponseService delegate) {
        return (ResponseService) Proxy.newProxyInstance(
                ResponseService.class.getClassLoader(),
                new Class<?>[] { ResponseService.class },
                (proxy, method, args) -> {
                    if (isCreateWithRequestOptions(method, args)) {
                        Response response = (Response) invoke(delegate, method, args);
                        return ResponsesOutputNormalizer.normalizeResponse(response);
                    }
                    return invoke(delegate, method, args);
                });
    }

    private static boolean isCreateWithRequestOptions(Method method, Object[] args) {
        return method.getName().equals("create")
                && args != null && args.length == 2
                && args[0] instanceof ResponseCreateParams;
    }

    // ---------- async ----------

    private static ResponseServiceAsync decorateAsync(ResponseServiceAsync delegate) {
        return (ResponseServiceAsync) Proxy.newProxyInstance(
                ResponseServiceAsync.class.getClassLoader(),
                new Class<?>[] { ResponseServiceAsync.class },
                (proxy, method, args) -> {
                    if (isCreateStreamingWithRequestOptions(method, args)) {
                        @SuppressWarnings("unchecked")
                        AsyncStreamResponse<ResponseStreamEvent> original =
                                (AsyncStreamResponse<ResponseStreamEvent>) invoke(delegate, method, args);
                        return new NormalizingStreamResponse(original);
                    }
                    return invoke(delegate, method, args);
                });
    }

    /** Spring AI 2.1.0 调用的是 {@code createStreaming(ResponseCreateParams, RequestOptions)} 双参重载。 */
    private static boolean isCreateStreamingWithRequestOptions(Method method, Object[] args) {
        if (!method.getName().equals("createStreaming") || args == null || args.length != 2) {
            return false;
        }
        // 排除 StructuredResponseCreateParams 重载（Spring AI 不走；保持原样以免破坏结构化输出）
        return args[0] instanceof ResponseCreateParams
                && !(args[0] instanceof StructuredResponseCreateParams);
    }

    /**
     * 只包装 {@code subscribe} 的 Handler：{@code onNext} 先补齐再交给 Spring AI 的 assembler；
     * {@code onCompleteFuture} / {@code close} 原样委托。
     */
    private static final class NormalizingStreamResponse
            implements AsyncStreamResponse<ResponseStreamEvent> {

        private final AsyncStreamResponse<ResponseStreamEvent> delegate;

        NormalizingStreamResponse(AsyncStreamResponse<ResponseStreamEvent> delegate) {
            this.delegate = delegate;
        }

        @Override
        public AsyncStreamResponse<ResponseStreamEvent> subscribe(Handler<? super ResponseStreamEvent> handler) {
            delegate.subscribe(new NormalizingHandler(handler));
            return this;
        }

        @Override
        public AsyncStreamResponse<ResponseStreamEvent> subscribe(Handler<? super ResponseStreamEvent> handler,
                Executor executor) {
            delegate.subscribe(new NormalizingHandler(handler), executor);
            return this;
        }

        @Override
        public CompletableFuture<Void> onCompleteFuture() {
            return delegate.onCompleteFuture();
        }

        @Override
        public void close() {
            delegate.close();
        }

        private static final class NormalizingHandler implements Handler<ResponseStreamEvent> {

            private final Handler<? super ResponseStreamEvent> delegate;

            NormalizingHandler(Handler<? super ResponseStreamEvent> delegate) {
                this.delegate = delegate;
            }

            @Override
            public void onNext(ResponseStreamEvent event) {
                delegate.onNext(ResponsesOutputNormalizer.normalizeEvent(event));
            }

            @Override
            public void onComplete(Optional<Throwable> error) {
                delegate.onComplete(error);
            }
        }
    }
}
