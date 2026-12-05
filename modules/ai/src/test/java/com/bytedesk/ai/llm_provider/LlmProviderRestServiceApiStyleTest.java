package com.bytedesk.ai.llm_provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.modelmapper.config.Configuration.AccessLevel;
import org.modelmapper.convention.MatchingStrategies;

import com.bytedesk.core.uid.UidUtils;
import org.mockito.Mockito;
import org.springframework.core.env.Environment;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * {@link LlmProviderRestService#resolveApiStyle} 与真实 create/update 路径的 apiStyle 行为回归
 * （规划 2026-12-03 §2.4 / §5「resolveApiStyle 行为」）。
 *
 * <p>这些行为是"存量不被动切换"的保证：create 不传 → 默认旧协议；update 不传 → 保留现值（含
 * {@code RESPONSES}）；显式 {@code RESPONSES} 对<b>所有</b> provider 类型开放（2026-12-05 放开，
 * 由各 provider service 按 apiStyle 分流，不在持久层按类型拦截）。此测试为回归保护，防止后续改动
 * 悄悄切换协议或重新引入类型限制。</p>
 *
 * <p>create/update 用例走<b>真实</b> {@code ModelMapper}（与生产 {@code BytedeskConfig.modelMapper()}
 * 相同的 STRICT / skipNull / 私有字段配置），只 mock repository 与 uid 生成器，确保断言的是
 * mapper → resolveApiStyle → save 的实际链路而非 helper。</p>
 */
class LlmProviderRestServiceApiStyleTest {

    private static final String UID = "prov_new_001";

    private LlmProviderRepository repository;

    private LlmProviderRestService service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(LlmProviderRepository.class);
        UidUtils uidUtils = Mockito.mock(UidUtils.class);
        when(uidUtils.getUid()).thenReturn(UID);
        service = new LlmProviderRestService(repository, productionModelMapper(), uidUtils,
                Mockito.mock(Environment.class));
    }

    /** 与生产 {@code BytedeskConfig.modelMapper()} 一致的配置。 */
    private static ModelMapper productionModelMapper() {
        ModelMapper modelMapper = new ModelMapper();
        modelMapper.getConfiguration()
                .setMatchingStrategy(MatchingStrategies.STRICT)
                .setSkipNullEnabled(true)
                .setFieldMatchingEnabled(true)
                .setAmbiguityIgnored(true)
                .setFieldAccessLevel(AccessLevel.PRIVATE);
        return modelMapper;
    }

    // ---------- resolveApiStyle (unit) ----------

    @Test
    void createWithoutApiStyleDefaultsToChatCompletionsIncludingOpenAi() {
        assertThat(LlmProviderRestService.resolveApiStyle(null, "openai", null))
                .isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
        assertThat(LlmProviderRestService.resolveApiStyle("   ", "deepseek", null))
                .isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
    }

    @Test
    void explicitResponsesOnOpenAiIsKept() {
        assertThat(LlmProviderRestService.resolveApiStyle("RESPONSES", "openai", null))
                .isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
        // 大小写不敏感
        assertThat(LlmProviderRestService.resolveApiStyle("responses", "openai", "CHAT_COMPLETIONS"))
                .isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
    }

    @Test
    void updateWithoutApiStyleKeepsPreviousIncludingResponses() {
        assertThat(LlmProviderRestService.resolveApiStyle(null, "openai", "RESPONSES"))
                .isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name(), "old clients must not silently disable Responses");
        assertThat(LlmProviderRestService.resolveApiStyle(null, "openai", "CHAT_COMPLETIONS"))
                .isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
        // previous 也为空（历史记录）→ 默认
        assertThat(LlmProviderRestService.resolveApiStyle(null, "openai", null))
                .isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
    }

    /** 2026-12-05：RESPONSES 对所有 provider 类型开放，不再在持久层按类型拦截。 */
    @Test
    void responsesIsAllowedOnNonOpenAiTypes() {
        for (String type : new String[] { "deepseek", "zhipuai", "volcengine", "dashscope", "aliyun_openai", "custom" }) {
            assertThat(LlmProviderRestService.resolveApiStyle("RESPONSES", type, null))
                    .as("type=%s", type)
                    .isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
        }
    }

    /** 切类型 openai → deepseek 且未提交 apiStyle：previous=RESPONSES 按现值保留（类型不再是非法组合）。 */
    @Test
    void typeSwitchToNonOpenAiWithPreviousResponsesKeepsResponses() {
        assertThat(LlmProviderRestService.resolveApiStyle(null, "deepseek", "RESPONSES"))
                .isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
    }

    @Test
    void invalidApiStyleValueIsRejected() {
        assertThatThrownBy(() -> LlmProviderRestService.resolveApiStyle("PROMPT_COMPLETIONS", "openai", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PROMPT_COMPLETIONS");
    }

    // ---------- create / update (real mapper path) ----------

    @Test
    void createNormalizesMissingApiStyleThroughRealMapper() {
        stubSave();
        LlmProviderRequest request = request("openai", null);

        LlmProviderResponse response = service.create(request);

        assertThat(response.getUid()).isEqualTo(UID);
        assertThat(response.getType()).isEqualTo("openai");
        assertThat(response.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
    }

    @Test
    void createKeepsExplicitResponsesOnOpenAiThroughRealMapper() {
        stubSave();
        LlmProviderRequest request = request("openai", "RESPONSES");

        LlmProviderResponse response = service.create(request);

        assertThat(response.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
    }

    @Test
    void createKeepsExplicitResponsesOnNonOpenAiThroughRealMapper() {
        stubSave();
        LlmProviderRequest request = request("deepseek", "RESPONSES");

        LlmProviderResponse response = service.create(request);

        assertThat(response.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
    }

    @Test
    void updateWithoutApiStyleKeepsStoredResponses() {
        LlmProviderEntity stored = entity("openai", "RESPONSES");
        when(repository.findByUid(UID)).thenReturn(Optional.of(stored));
        when(repository.save(any(LlmProviderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        // 旧客户端只改昵称，不带 apiStyle
        LlmProviderRequest request = LlmProviderRequest.builder()
                .uid(UID).nickname("renamed").type("openai").build();

        service.update(request);

        assertThat(stored.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name(),
                "editing nickname must not flip the API style");
        assertThat(stored.getNickname()).isEqualTo("renamed");
    }

    /** 切类型 openai → deepseek 且未提交 apiStyle：previous=RESPONSES 保留（类型不再是非法组合）。 */
    @Test
    void updateTypeSwitchToNonOpenAiKeepsPreviousResponses() {
        LlmProviderEntity stored = entity("openai", "RESPONSES");
        when(repository.findByUid(UID)).thenReturn(Optional.of(stored));
        when(repository.save(any(LlmProviderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        LlmProviderRequest request = LlmProviderRequest.builder()
                .uid(UID).type("deepseek").build();

        service.update(request);

        assertThat(stored.getType()).isEqualTo("deepseek");
        assertThat(stored.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.RESPONSES.name());
    }

    @Test
    void updateWithExplicitChatCompletionsRollsBackStoredResponses() {
        LlmProviderEntity stored = entity("openai", "RESPONSES");
        when(repository.findByUid(UID)).thenReturn(Optional.of(stored));
        when(repository.save(any(LlmProviderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        // 管理端受权回滚：显式提交 CHAT_COMPLETIONS
        LlmProviderRequest request = request("openai", "CHAT_COMPLETIONS");
        request.setUid(UID);

        service.update(request);

        assertThat(stored.getApiStyle()).isEqualTo(LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
    }

    // ---------- helpers ----------

    private void stubSave() {
        when(repository.save(any(LlmProviderEntity.class))).thenAnswer(inv -> {
            LlmProviderEntity e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "uid", e.getUid() != null ? e.getUid() : UID);
            return e;
        });
    }

    private static LlmProviderRequest request(String type, String apiStyle) {
        return LlmProviderRequest.builder()
                .nickname("n")
                .type(type)
                .apiStyle(apiStyle)
                .baseUrl("https://api.openai.com")
                .apiKey("sk-x")
                .build();
    }

    private static LlmProviderEntity entity(String type, String apiStyle) {
        return LlmProviderEntity.builder()
                .uid(UID)
                .nickname("orig")
                .type(type)
                .apiStyle(apiStyle)
                .baseUrl("https://api.openai.com")
                .apiKey("sk-x")
                .build();
    }
}
