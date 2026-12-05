package com.bytedesk.ai.provider.volcengine;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.volcengine.ark.runtime.Const;
import com.volcengine.ark.runtime.exception.ArkAPIError;
import com.volcengine.ark.runtime.exception.ArkHttpException;
import com.volcengine.ark.runtime.interceptor.AuthenticationInterceptor;
import com.volcengine.ark.runtime.interceptor.RetryInterceptor;
import com.volcengine.ark.runtime.models.chat.ChatCompletionRequest;
import com.volcengine.ark.runtime.models.chat.ChatCompletionResponse;
import com.volcengine.ark.runtime.models.chat.ChatCompletionStreamResponse;
import com.volcengine.ark.runtime.models.file.FileListResponse;
import com.volcengine.ark.runtime.models.responses.ClearThinkingKeep;
import com.volcengine.ark.runtime.models.responses.ClearToolUses;
import com.volcengine.ark.runtime.models.responses.ThinkingTurnsParam;
import com.volcengine.ark.runtime.models.tokenization.TokenizationResponse;
import com.volcengine.ark.runtime.service.ArkApi;
import com.volcengine.ark.runtime.service.ArkBaseService;
import com.volcengine.ark.runtime.utils.SSE;
import com.volcengine.ark.runtime.utils.UnknownVariantHandler;

import io.reactivex.BackpressureStrategy;
import io.reactivex.Flowable;
import io.reactivex.Single;
import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.HttpException;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.adapter.rxjava2.RxJava2CallAdapterFactory;
import retrofit2.converter.jackson.JacksonConverterFactory;

/**
 * 方舟官方 SDK 客户端工厂。
 *
 * <p>与官方 {@code ArkService}（com.volcengine:ark-runtime 0.17.0）功能等价、
 * 实现逐行对齐，仅有一处差异：Jackson 命名策略改用
 * {@link PropertyNamingStrategies#SNAKE_CASE}。</p>
 *
 * <p>原因：官方 0.17.0 的 {@code ArkService} 静态初始化引用
 * {@code PropertyNamingStrategy.SNAKE_CASE}（Jackson 2.13 起废弃、2.21 移除），
 * 本项目 Jackson 2.21.2 下该类无法加载（NoSuchFieldError）。官方在
 * volcengine-java-sdk 2.0.0 已修复此问题，但新版 ark-runtime 尚未跟进
 * （见 volcengine/volcengine-java-sdk#126、#132）。{@code ArkApi}、拦截器、
 * 模型类（{@code models.chat.*}）本身均安全，故此处仅替换便捷包装类；
 * 同理 SDK 的 {@code ResponseBodyCallback} 静态初始化会回调
 * {@code ArkService.defaultObjectMapper()}，改用本地移植
 * {@link ArkSseCallback}；{@code RequestIdInterceptor} 依赖被排除的
 * commons-lang 2.x，改用本地移植 {@link ArkRequestIdInterceptor}。</p>
 *
 * <p>用法与官方一致：{@code ArkServiceFactory.createService(apiKey, baseUrl)}
 * 返回的 {@link ArkApi} + 本工厂的静态方法完成同步/流式调用。</p>
 */
public final class ArkServiceFactory {

    private ArkServiceFactory() {
    }

    /** 与官方 ArkService.defaultObjectMapper() 一致（仅 SNAKE_CASE 引用修复）。 */
    public static ObjectMapper defaultObjectMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .addHandler(new UnknownVariantHandler())
                .defaultPropertyInclusion(JsonInclude.Value.construct(
                        JsonInclude.Include.NON_NULL, JsonInclude.Include.NON_NULL))
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .build();
    }

    /**
     * 平台类接口（Files / Tokenization / Managed Agents）专用 ObjectMapper：在默认基础上注册 mixin，
     * 修正 SDK 对 {@code object} 字段的过严枚举校验。
     *
     * <p>背景：ark-runtime 0.20.0 的 {@code FileListResponse.ObjectEnum} 仅含 {@code "file"}、
     * {@code TokenizationResponse.ObjectEnum} 仅含 {@code "list"}，而方舟实际返回的 {@code object} 值
     * 与之不一致（如文件列表返回 {@code "list"}），导致反序列化直接抛
     * {@code IllegalArgumentException: Unexpected value}。此处通过自定义反序列化器：
     * 已知值按原样映射，未知值回落到枚举首个常量（该字段仅作文档标识，不参与业务判断）。</p>
     */
    public static ObjectMapper platformObjectMapper() {
        ObjectMapper mapper = defaultObjectMapper();
        SimpleModule module = new SimpleModule("ark-platform-loose-object");
        module.addDeserializer(FileListResponse.ObjectEnum.class, new LenientEnumDeserializer<>(FileListResponse.ObjectEnum.class));
        module.addDeserializer(TokenizationResponse.ObjectEnum.class,
                new LenientEnumDeserializer<>(TokenizationResponse.ObjectEnum.class));
        mapper.registerModule(module);
        return mapper;
    }

    /**
     * 宽松枚举反序列化器：匹配已知值，否则回落到枚举首个常量（{@code null} 保持 {@code null}）。
     *
     * @param <T> 枚举类型
     */
    public static class LenientEnumDeserializer<T extends Enum<T>> extends StdDeserializer<T> {

        private static final long serialVersionUID = 1L;

        private final Class<T> type;

        public LenientEnumDeserializer(Class<T> type) {
            super(type);
            this.type = type;
        }

        @Override
        public T deserialize(com.fasterxml.jackson.core.JsonParser p,
                com.fasterxml.jackson.databind.DeserializationContext ctxt) throws IOException {
            String value = p.getValueAsString();
            if (value == null) {
                return null;
            }
            for (T constant : type.getEnumConstants()) {
                // 兼容 SDK 枚举的 getValue()/toString() 两种取值方式
                String candidate;
                try {
                    candidate = (String) type.getMethod("getValue").invoke(constant);
                } catch (Exception e) {
                    candidate = constant.toString();
                }
                if (value.equals(candidate) || value.equalsIgnoreCase(constant.name())) {
                    return constant;
                }
            }
            return type.getEnumConstants()[0];
        }
    }

    /** 与官方 ArkService.defaultApiKeyClient() 对齐（apiKey 鉴权 + 重试；
     * RequestIdInterceptor 因 commons-lang 2.x 依赖换成本地移植，见 {@link ArkRequestIdInterceptor}）。 */
    public static OkHttpClient defaultApiKeyClient(String apiKey) {
        return new OkHttpClient.Builder()
                .addInterceptor(new AuthenticationInterceptor(apiKey))
                .addInterceptor(new ArkRequestIdInterceptor())
                .addInterceptor(new RetryInterceptor(ArkBaseService.DEFAULT_RETRY_TIMES))
                .connectionPool(new OkHttpClient().connectionPool())
                .readTimeout(ArkBaseService.DEFAULT_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .build();
    }

    public static ArkApi createApi(String apiKey, String baseUrl) {
        return createApi(apiKey, baseUrl, defaultObjectMapper());
    }

    /**
     * 自定义 ObjectMapper 的 {@link ArkApi} 构建（供需要修正 SDK 序列化差异的调用方使用）。
     *
     * <p>背景：ark-runtime 0.20.0 的 {@code responses.ClearThinkingKeep} 是 oneOf 包装类，
     * 会把 {@code keep} 序列化为 {@code {"thinking_turn_params":{...}}} /
     * {@code {"all":"all"}}，而方舟官方文档要求扁平结构
     * {@code {"type":"thinking_turns","value":N}} / {@code "all"}；
     * 且 {@code ClearToolUses.clearToolInputs} 标注为 ALWAYS，会发出 {@code null}。
     * 本方法通过 Jackson mixin 修正这两处（仅影响 Responses API 的 context_management），
     * 不改动 SDK 本身与默认 mapper。</p>
     */
    public static ArkApi createApi(String apiKey, String baseUrl, ObjectMapper objectMapper) {
        return createRetrofit(apiKey, baseUrl, objectMapper).create(ArkApi.class);
    }

    /**
     * 按与 {@link ArkApi} 相同的 client / converter / adapter 构建任意 Retrofit 接口，
     * 供需要补齐 SDK 缺失 part 的本地接口（如 Files API 顶层 {@code model}）使用。
     */
    public static <T> T createApi(Class<T> apiType, String apiKey, String baseUrl, ObjectMapper objectMapper) {
        return createRetrofit(apiKey, baseUrl, objectMapper).create(apiType);
    }

    private static Retrofit createRetrofit(String apiKey, String baseUrl, ObjectMapper objectMapper) {
        Retrofit.Builder builder = new Retrofit.Builder()
                .baseUrl(ensureTrailingSlash(baseUrl))
                .client(defaultApiKeyClient(apiKey))
                .addConverterFactory(JacksonConverterFactory.create(objectMapper));
        return builder.addCallAdapterFactory(RxJava2CallAdapterFactory.create()).build();
    }

    /**
     * Responses API 专用的 ObjectMapper：在默认基础上注册 mixin，修正 context_management 的序列化差异
     * （见 {@link #createApi(String, String, ObjectMapper)}）。
     */
    public static ObjectMapper responsesObjectMapper() {
        ObjectMapper mapper = defaultObjectMapper();
        mapper.addMixIn(ClearThinkingKeep.class, ClearThinkingKeepFlatMixin.class);
        mapper.registerModule(responsesModule());
        return mapper;
    }

    /** 将 {@code ClearThinkingKeep} 扁平化为官方文档结构：{@code {"type":"thinking_turns","value":N}} 或 {@code "all"}。 */
    @JsonSerialize(using = ClearThinkingKeepFlatSerializer.class)
    private abstract static class ClearThinkingKeepFlatMixin {
    }

    /** 注册到 Responses mapper 的模块：扁平化 {@code ClearThinkingKeep}，省略 null 的 {@code clear_tool_inputs}。 */
    static com.fasterxml.jackson.databind.module.SimpleModule responsesModule() {
        com.fasterxml.jackson.databind.module.SimpleModule module =
                new com.fasterxml.jackson.databind.module.SimpleModule("ark-responses-fixes");
        module.setSerializerModifier(new com.fasterxml.jackson.databind.ser.BeanSerializerModifier() {
            @Override
            public List<com.fasterxml.jackson.databind.ser.BeanPropertyWriter> changeProperties(
                    com.fasterxml.jackson.databind.SerializationConfig config,
                    com.fasterxml.jackson.databind.BeanDescription beanDesc,
                    List<com.fasterxml.jackson.databind.ser.BeanPropertyWriter> beanProperties) {
                if (ClearToolUses.class.isAssignableFrom(beanDesc.getBeanClass())) {
                    for (int i = 0; i < beanProperties.size(); i++) {
                        com.fasterxml.jackson.databind.ser.BeanPropertyWriter w = beanProperties.get(i);
                        if ("clear_tool_inputs".equals(w.getName())) {
                            beanProperties.set(i, new SuppressNullPropertyWriter(w));
                        }
                    }
                }
                return super.changeProperties(config, beanDesc, beanProperties);
            }
        });
        return module;
    }

    /** 包装已有属性写入器，值为 null 时整体跳过（覆盖 SDK 标注的 ALWAYS）。 */
    private static final class SuppressNullPropertyWriter extends com.fasterxml.jackson.databind.ser.BeanPropertyWriter {

        private static final long serialVersionUID = 1L;

        SuppressNullPropertyWriter(com.fasterxml.jackson.databind.ser.BeanPropertyWriter base) {
            super(base);
        }

        @Override
        public void serializeAsField(Object bean, JsonGenerator gen, SerializerProvider prov) throws Exception {
            Object value = get(bean);
            if (value == null) {
                return;
            }
            super.serializeAsField(bean, gen, prov);
        }
    }

    /** {@link ClearThinkingKeep} 扁平化序列化器。 */
    private static final class ClearThinkingKeepFlatSerializer extends JsonSerializer<ClearThinkingKeep> {

        @Override
        public void serialize(ClearThinkingKeep value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
                return;
            }
            ClearThinkingKeep.AllEnum all = value.getAll();
            if (all != null) {
                // AllEnum.value 非 final，getValue() 无非空保证；仅在有值时按官方文档输出 "all" 字符串
                String allValue = all.getValue();
                if (allValue != null) {
                    gen.writeString(allValue);
                    return;
                }
            }
            gen.writeStartObject();
            ThinkingTurnsParam p = value.getThinkingTurnParams();
            if (p != null) {
                if (p.getType() != null) {
                    gen.writeStringField("type", p.getType().getValue());
                }
                if (p.getValue() != null) {
                    gen.writeNumberField("value", p.getValue());
                }
            }
            gen.writeEndObject();
        }
    }

    /** 同步对话补全（与官方 ArkService.createChatCompletion 等价，含 HttpException 翻译）。 */
    public static ChatCompletionResponse createChatCompletion(ArkApi api, ChatCompletionRequest request) {
        return execute(api.createChatCompletion(request, request.getModel(), new HashMap<>()));
    }

    /** 流式对话补全（与官方 ArkService.streamChatCompletion 等价：stream=true + SSE 解析）。 */
    public static Flowable<ChatCompletionStreamResponse> streamChatCompletion(
            ArkApi api, ChatCompletionRequest request) {
        request.setStream(true);
        return stream(api.streamChatCompletion(request, request.getModel(), new HashMap<>()),
                ChatCompletionStreamResponse.class);
    }

    /** 与官方 ArkService.execute(Single) 一致（HttpException → ArkHttpException）。 */
    public static <T> T execute(Single<T> apiCall) {
        try {
            return apiCall.blockingGet();
        } catch (HttpException e) {
            throw translateHttpException(e);
        }
    }

    /** 与官方 ArkService.stream(Call, Class) 一致。 */
    public static <T> Flowable<T> stream(Call<okhttp3.ResponseBody> apiCall, Class<T> cl) {
        return stream(apiCall).map(sse -> defaultObjectMapper().readValue(sse.getData(), cl));
    }

    /** 与官方 ArkService.stream(Call) 一致（仅 ResponseBodyCallback 换成本地 ArkSseCallback）。 */
    public static Flowable<SSE> stream(Call<okhttp3.ResponseBody> apiCall) {
        return Flowable.create(
                emitter -> apiCall.enqueue(new ArkSseCallback(emitter, false)),
                BackpressureStrategy.BUFFER);
    }

    /** 与官方 ArkService.translateHttpException 一致。 */
    private static ArkHttpException translateHttpException(HttpException exception) {
        String requestId = "";
        String responseBody = null;
        try {
            Response<?> response = exception.response();
            if (response != null) {
                requestId = response.headers().get(Const.SERVER_REQUEST_HEADER);
                if (responseIdBlank(requestId)) {
                    requestId = response.raw() != null && response.raw().request().header(Const.CLIENT_REQUEST_HEADER) != null
                            ? response.raw().request().header(Const.CLIENT_REQUEST_HEADER) : "";
                }
            }
        } catch (Exception ignored) {
            // 保留状态码与请求 ID 兜底
        }
        try {
            Response<?> response = exception.response();
            if (response != null) {
                okhttp3.ResponseBody errorBody = response.errorBody();
                if (errorBody != null) {
                    responseBody = errorBody.string();
                }
            }
        } catch (IOException ignored) {
            // 读取失败时保留状态码
        }
        ArkAPIError error = ArkAPIError.fromResponseBody(defaultObjectMapper(), responseBody, exception.getMessage());
        return new ArkHttpException(error, exception, exception.code(), requestId);
    }

    private static boolean responseIdBlank(String requestId) {
        return requestId == null || requestId.isEmpty();
    }

    private static String ensureTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return ArkBaseService.BASE_URL + "/";
        }
        String trimmed = baseUrl.trim();
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }
}
