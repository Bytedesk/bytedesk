package com.bytedesk.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.baidu.SpringAIBaiduService;
import com.bytedesk.ai.provider.custom.SpringAICustomService;
import com.bytedesk.ai.provider.deepseek.SpringAIDeepseekService;
import com.bytedesk.ai.provider.gitee.SpringAIGiteeService;
import com.bytedesk.ai.provider.minimax.SpringAIMinimaxService;
import com.bytedesk.ai.provider.moonshot.SpringAIMoonshotService;
import com.bytedesk.ai.provider.ollama.SpringAIOllamaService;
import com.bytedesk.ai.provider.openai.SpringAIOpenaiService;
import com.bytedesk.ai.provider.siliconflow.SpringAISiliconFlowService;
import com.bytedesk.ai.provider.tencent.SpringAITencentService;
import com.bytedesk.ai.provider.volcengine.SpringAIVolcengineService;
import com.bytedesk.ai.provider.aliyun.dashscope.DashscopeService;
import com.bytedesk.ai.provider.aliyun.openai.springai.SpringAIAliyunOpenaiService;
import com.bytedesk.ai.provider.zhipuai.ZhipuaiService;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.robot.RobotUtils;
import com.bytedesk.core.llm.LlmProviderConstants;

/**
 * 用<b>真实</b>的 {@link BaseModuleAIServiceProvider} + {@link SpringAIServiceRegistry} 验证 {@code openai}
 * 的生产注册（规划 2026-12-03 §3.2「注册回归」/ §5「注册 + visitor 路由」）。
 *
 * <p>不能用测试里手工 {@code put("openai", ...)} 的 Map 来"证明"生产注册正确——那绕过了真实的注册实现。
 * 这里按构造器参数顺序装配 provider，再经 registry 的 {@code @PostConstruct} 逻辑聚合，断言：</p>
 * <ul>
 * <li>{@code openai} 解析到 {@link SpringAIOpenaiService} 具体实例（注册前会落到 CustomService）；</li>
 * <li>其他已注册类型（含 {@code custom} 兜底）保持不变；</li>
 * <li>未注册类型仍回落到 CustomService（既有行为，与本次目标无关的类型不在范围）。</li>
 * </ul>
 */
class SpringAIServiceRegistryOpenAiRegistrationTest {

    @Test
    void openAiIsResolvedToSpringAIOpenaiServiceViaRealProvider() {
        SpringAIOpenaiService openai = mock(SpringAIOpenaiService.class);
        SpringAICustomService custom = mock(SpringAICustomService.class);
        SpringAIServiceRegistry registry = registryWith(openai, custom);
        registry.registerServices();

        SpringAIService resolved = registry.getServiceByProviderName(LlmProviderConstants.OPENAI);

        assertSame(openai, resolved, "openai must resolve to SpringAIOpenaiService, not the CustomService fallback");
        assertInstanceOf(SpringAIOpenaiService.class, resolved);
        assertTrue(registry.isServiceAvailable(LlmProviderConstants.OPENAI));
    }

    @Test
    void otherRegisteredTypesAreUnchangedAfterRegisteringOpenAi() {
        SpringAIDeepseekService deepseek = mock(SpringAIDeepseekService.class);
        ZhipuaiService zhipuai = mock(ZhipuaiService.class);
        DashscopeService dashscope = mock(DashscopeService.class);
        SpringAICustomService custom = mock(SpringAICustomService.class);
        BaseModuleAIServiceProvider baseProvider = provider(Optional.of(mock(SpringAIOpenaiService.class)),
                Optional.of(deepseek), Optional.of(zhipuai), Optional.of(dashscope), custom);
        baseProvider.registerServices();
        // registry.registerServices() 会原地排序 provider 列表，必须传可变 List
        SpringAIServiceRegistry registry = new SpringAIServiceRegistry(
                new java.util.ArrayList<>(List.of(baseProvider)), Optional.of(custom));
        registry.registerServices();

        assertSame(deepseek, registry.getServiceByProviderName(LlmProviderConstants.DEEPSEEK));
        assertSame(zhipuai, registry.getServiceByProviderName(LlmProviderConstants.ZHIPUAI));
        assertSame(dashscope, registry.getServiceByProviderName(LlmProviderConstants.DASHSCOPE));
        assertSame(custom, registry.getServiceByProviderName(LlmProviderConstants.CUSTOM));
        assertNotSame(custom, registry.getServiceByProviderName(LlmProviderConstants.OPENAI));
    }

    @Test
    void unregisteredTypeStillFallsBackToCustomService() {
        SpringAICustomService custom = mock(SpringAICustomService.class);
        SpringAIServiceRegistry registry = registryWith(mock(SpringAIOpenaiService.class), custom);
        registry.registerServices();

        // openrouter 等未注册类型不在本次范围：保持既有 CustomService 兜底行为
        assertSame(custom, registry.getServiceByProviderName("openrouter"));
    }

    /**
     * visitor 路由的关键一跳（规划 §5「注册 + visitor 路由」）：
     * {@code RobotService.processAIWithFallback} 用 {@code RobotUtils.getAIProviderName(robot)}
     * （= {@code llm.textProvider} 小写）查注册表。用真实 {@link RobotUtils} 产生 provider 名，
     * 断言落到 {@link SpringAIOpenaiService} 而非 CustomService——这是注册前后的行为差异所在。
     * textProvider 大小写不敏感（admin 可能存 "OpenAI"）。
     */
    @Test
    void robotTextProviderOpenAiRoutesToSpringAIOpenaiServiceNotCustomService() {
        SpringAIOpenaiService openai = mock(SpringAIOpenaiService.class);
        SpringAICustomService custom = mock(SpringAICustomService.class);
        SpringAIServiceRegistry registry = registryWith(openai, custom);
        registry.registerServices();

        for (String textProvider : List.of("openai", "OpenAI", "OPENAI")) {
            RobotProtobuf robot = RobotProtobuf.builder()
                    .uid("rt_001")
                    .orgUid("df_org_uid")
                    .llm(RobotLlm.builder()
                            .textProvider(textProvider)
                            .textProviderUid("prov_openai_001")
                            .textModel("gpt-4o")
                            .build())
                    .build();

            String providerName = RobotUtils.getAIProviderName(robot);
            assertEquals("openai", providerName, "textProvider must be lowercased for registry lookup");

            SpringAIService resolved = registry.getServiceByProviderName(providerName);
            assertSame(openai, resolved, "textProvider=" + textProvider + " must resolve to SpringAIOpenaiService");
            assertNotSame(custom, resolved,
                    "must NOT silently fall back to CustomService (the pre-registration behaviour that dropped apiStyle)");
        }
    }

    /** 注册前（无 openai bean）同一机器人会落到 CustomService——作为对照，说明修复的必要性。 */
    @Test
    void withoutOpenAiRegistrationSameRobotFallsToCustomService() {
        SpringAICustomService custom = mock(SpringAICustomService.class);
        SpringAIServiceRegistry registry = registryWith(null, custom);
        registry.registerServices();

        RobotProtobuf robot = RobotProtobuf.builder()
                .uid("rt_001").orgUid("df_org_uid")
                .llm(RobotLlm.builder().textProvider("openai").textProviderUid("p").textModel("gpt-4o").build())
                .build();

        assertSame(custom, registry.getServiceByProviderName(RobotUtils.getAIProviderName(robot)),
                "pre-registration behaviour: Responses apiStyle would be silently ignored");
    }

    @Test
    void openAiFallsBackToCustomServiceOnlyWhenBeanAbsent() {
        SpringAICustomService custom = mock(SpringAICustomService.class);
        SpringAIServiceRegistry registry = registryWith(null, custom);
        registry.registerServices();

        assertSame(custom, registry.getServiceByProviderName(LlmProviderConstants.OPENAI),
                "without the openai bean the registry keeps its historical fallback");
    }

    @Test
    void realProviderRegistersExactlyThePreviousTypesPlusOpenAi() {
        SpringAIOpenaiService openai = mock(SpringAIOpenaiService.class);
        SpringAICustomService custom = mock(SpringAICustomService.class);
        // 全部 14 个 bean 都在场：注册集合应恰为"原 13 个类型 + openai"，不得夹带其他未验证类型
        BaseModuleAIServiceProvider provider = new BaseModuleAIServiceProvider(
                Optional.of(mock(SpringAIDeepseekService.class)),
                Optional.of(mock(ZhipuaiService.class)),
                Optional.of(mock(DashscopeService.class)),
                Optional.of(mock(SpringAIAliyunOpenaiService.class)),
                Optional.of(mock(SpringAIOllamaService.class)),
                Optional.of(mock(SpringAISiliconFlowService.class)),
                Optional.of(mock(SpringAIGiteeService.class)),
                Optional.of(mock(SpringAITencentService.class)),
                Optional.of(mock(SpringAIBaiduService.class)),
                Optional.of(mock(SpringAIVolcengineService.class)),
                Optional.of(mock(SpringAIMinimaxService.class)),
                Optional.of(mock(SpringAIMoonshotService.class)),
                Optional.of(openai),
                Optional.of(custom));
        provider.registerServices();

        assertSame(openai, provider.getService(LlmProviderConstants.OPENAI));
        assertSame(custom, provider.getService(LlmProviderConstants.CUSTOM));
        assertEquals(Set.of(
                LlmProviderConstants.OPENAI, LlmProviderConstants.CUSTOM, LlmProviderConstants.DEEPSEEK,
                LlmProviderConstants.ZHIPUAI, LlmProviderConstants.DASHSCOPE, LlmProviderConstants.ALIYUN_OPENAI,
                LlmProviderConstants.OLLAMA, LlmProviderConstants.SILICONFLOW, LlmProviderConstants.GITEE,
                LlmProviderConstants.TENCENT, LlmProviderConstants.BAIDU, LlmProviderConstants.VOLCENGINE,
                LlmProviderConstants.MINIMAX, LlmProviderConstants.MOONSHOT),
                provider.getSupportedProviders(),
                "registering openai must not add openrouter/anthropic/gemini or any other unverified type");
    }

    // ---------- helpers ----------

    private static SpringAIServiceRegistry registryWith(SpringAIOpenaiService openai,
            SpringAICustomService custom) {
        BaseModuleAIServiceProvider baseProvider = provider(Optional.ofNullable(openai), custom);
        // @PostConstruct 在容器外不会触发：必须显式执行 provider 的真实注册逻辑，否则 registry 聚合到空集合
        baseProvider.registerServices();
        return new SpringAIServiceRegistry(new java.util.ArrayList<>(List.of(baseProvider)),
                Optional.ofNullable(custom));
    }

    /**
     * 按字段声明顺序构造真实 {@link BaseModuleAIServiceProvider}（Lombok {@code @RequiredArgsConstructor}），
     * 仅本测试关心的类型传入实例，其余传空 Optional 以模拟 bean 不存在。
     */
    private static BaseModuleAIServiceProvider provider(Optional<SpringAIOpenaiService> openai,
            SpringAICustomService custom) {
        return provider(openai, Optional.empty(), Optional.empty(), Optional.empty(), custom);
    }

    private static BaseModuleAIServiceProvider provider(Optional<SpringAIOpenaiService> openai,
            Optional<SpringAIDeepseekService> deepseek, Optional<ZhipuaiService> zhipuai,
            Optional<DashscopeService> dashscope, SpringAICustomService custom) {
        return new BaseModuleAIServiceProvider(
                deepseek,                                               // 1 springAIDeepseekService
                zhipuai,                                                // 2 zhipuaiService
                dashscope,                                              // 3 springAIDashscopeService
                Optional.<SpringAIAliyunOpenaiService>empty(),          // 4 springAIAliyunOpenaiService
                Optional.<SpringAIOllamaService>empty(),                // 5 springAIOllamaService
                Optional.<SpringAISiliconFlowService>empty(),           // 6 springAISiliconFlowService
                Optional.<SpringAIGiteeService>empty(),                 // 7 springAIGiteeService
                Optional.<SpringAITencentService>empty(),               // 8 springAITencentService
                Optional.<SpringAIBaiduService>empty(),                 // 9 springAIBaiduService
                Optional.<SpringAIVolcengineService>empty(),            // 10 springAIVolcengineService
                Optional.<SpringAIMinimaxService>empty(),               // 11 springAIMinimaxService
                Optional.<SpringAIMoonshotService>empty(),              // 12 springAIMoonshotService
                openai,                                                 // 13 springAIOpenaiService
                Optional.ofNullable(custom));                           // 14 springAICustomService
    }
}
