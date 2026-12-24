package com.bytedesk.core.system_config.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.jasypt.encryption.StringEncryptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.bytedesk.core.system_config.SystemConfigRestService;
import com.bytedesk.core.system_config.utils.PlatformSecretUtils;

/**
 * 实时语音两级配置解析：组织 > 平台 > 静态；API Key 解密 fail closed；URL host allowlist。
 */
class RealtimeVoiceConfigResolverTest {

    /** 测试用可逆"加密器"：ENC 前后缀由 PlatformSecretUtils 包裹，这里只做简单反转 */
    private static final StringEncryptor TEST_ENCRYPTOR = new StringEncryptor() {
        @Override
        public String encrypt(String message) {
            return new StringBuilder(message).reverse().toString();
        }

        @Override
        public String decrypt(String encryptedMessage) {
            return new StringBuilder(encryptedMessage).reverse().toString();
        }
    };

    private SystemConfigRestService systemConfigRestService;
    private MockEnvironment environment;
    private Map<String, String> platformOverrides;
    private RealtimeVoiceConfigResolver resolver;

    @BeforeEach
    void setUp() {
        PlatformSecretUtils.init(() -> TEST_ENCRYPTOR);
        systemConfigRestService = mock(SystemConfigRestService.class);
        environment = new MockEnvironment();
        platformOverrides = new HashMap<>();
        when(systemConfigRestService.getOverrideValues(anyString())).thenReturn(platformOverrides);
        resolver = new RealtimeVoiceConfigResolver(systemConfigRestService, environment);
    }

    @AfterEach
    void tearDown() {
        PlatformSecretUtils.init(null);
    }

    @Test
    void apiKeyPrefersOrganizationThenPlatformThenStatic() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_API_KEY, PlatformSecretUtils.encrypt("platform-key"));
        environment.setProperty("spring.ai.dashscope.api-key", "static-key");

        Map<String, String> org = new HashMap<>();
        org.put(RealtimeVoiceConfigConsts.KEY_API_KEY, PlatformSecretUtils.encrypt("org-key"));

        assertEquals("org-key", resolver.resolveApiKey(org));
        assertEquals("platform-key", resolver.resolveApiKey(new HashMap<>()));
        assertEquals("platform-key", resolver.resolveApiKey(null));
    }

    @Test
    void apiKeyFallsBackToStaticPropertiesInDeclaredOrder() {
        environment.setProperty("spring.ai.dashscope.audio.synthesis.api-key", "audio-key");
        environment.setProperty("spring.ai.dashscope.api-key", "main-key");

        assertEquals("audio-key", resolver.resolveApiKey(null));

        environment.setProperty("spring.ai.dashscope.audio.synthesis.api-key", "");
        assertEquals("main-key", resolver.resolveApiKey(null));
    }

    @Test
    void apiKeyReturnsNullWhenNothingConfigured() {
        assertNull(resolver.resolveApiKey(null));
    }

    @Test
    void apiKeyRejectsPlaintextStoredValue() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_API_KEY, "plaintext-secret");

        RealtimeVoiceConfigException ex = assertThrows(RealtimeVoiceConfigException.class,
                () -> resolver.resolveApiKey(null));
        assertTrue(ex.getMessage().contains("not encrypted"));
    }

    @Test
    void apiKeyRejectsUndecryptableCiphertext() {
        // 构造合法 ENC(...) 包裹、但解密后仍是 ENC(...) 的值（模拟密钥不匹配/双重加密）。
        // 测试加密器为反转，故先反转目标明文再由 PlatformSecretUtils 包裹 ENC 前后缀。
        String inner = "ENC(fake-inner)";
        String stored = "ENC(" + new StringBuilder(inner).reverse().toString() + ")";

        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_API_KEY, stored);

        RealtimeVoiceConfigException ex = assertThrows(RealtimeVoiceConfigException.class,
                () -> resolver.resolveApiKey(null));
        assertTrue(ex.getMessage().contains("could not be decrypted"));
    }

    @Test
    void apiKeyRejectsOrganizationPlaintextEvenIfPlatformIsValid() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_API_KEY, PlatformSecretUtils.encrypt("platform-key"));
        Map<String, String> org = new HashMap<>();
        org.put(RealtimeVoiceConfigConsts.KEY_API_KEY, "org-plaintext");

        // 组织层存在但不可信 → 显式失败，不静默降到平台层
        assertThrows(RealtimeVoiceConfigException.class, () -> resolver.resolveApiKey(org));
    }

    @Test
    void wsUrlPrefersOrganizationThenPlatformThenPropertyDefault() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_WS_URL,
                "wss://dashscope.aliyuncs.com/api-ws/v1/platform");
        environment.setProperty(RealtimeVoiceConfigConsts.PROPERTY_WS_URL,
                "wss://dashscope.aliyuncs.com/api-ws/v1/property");

        Map<String, String> org = new HashMap<>();
        org.put(RealtimeVoiceConfigConsts.KEY_WS_URL, "wss://dashscope.aliyuncs.com/api-ws/v1/org");

        assertEquals("wss://dashscope.aliyuncs.com/api-ws/v1/org", resolver.resolveWsUrl(org));
        assertEquals("wss://dashscope.aliyuncs.com/api-ws/v1/platform", resolver.resolveWsUrl(null));

        platformOverrides.clear();
        assertEquals("wss://dashscope.aliyuncs.com/api-ws/v1/property", resolver.resolveWsUrl(null));
    }

    @Test
    void wsUrlFallsBackToBuiltInDefault() {
        assertEquals(RealtimeVoiceConfigConsts.DEFAULT_WS_URL, resolver.resolveWsUrl(null));
    }

    @Test
    void wsUrlRejectsHostOutsideAllowlist() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_WS_URL, "wss://evil.example.com/realtime");

        RealtimeVoiceConfigException ex = assertThrows(RealtimeVoiceConfigException.class,
                () -> resolver.resolveWsUrl(null));
        assertTrue(ex.getMessage().contains("not in the allowed host list"));
    }

    @Test
    void wsUrlAcceptsExtraHostFromAllowedHostsProperty() {
        environment.setProperty(RealtimeVoiceConfigConsts.PROPERTY_ALLOWED_HOSTS,
                "dashscope.aliyuncs.com, proxy.example.com");
        Map<String, String> org = new HashMap<>();
        org.put(RealtimeVoiceConfigConsts.KEY_WS_URL, "wss://proxy.example.com/realtime");

        assertEquals("wss://proxy.example.com/realtime", resolver.resolveWsUrl(org));
    }

    @Test
    void promptsPreferOrganizationThenPlatformThenBuiltIn() {
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_INSTRUCTIONS_SUFFIX, "platform-suffix");
        platformOverrides.put(RealtimeVoiceConfigConsts.KEY_DEFAULT_INSTRUCTIONS, "platform-persona");
        Map<String, String> org = new HashMap<>();
        org.put(RealtimeVoiceConfigConsts.KEY_INSTRUCTIONS_SUFFIX, "org-suffix");

        assertEquals("org-suffix", resolver.resolveInstructionsSuffix(org));
        assertEquals("platform-persona", resolver.resolveDefaultInstructions(org));
        assertEquals("platform-suffix", resolver.resolveInstructionsSuffix(null));

        platformOverrides.clear();
        assertEquals(RealtimeVoiceConfigConsts.DEFAULT_INSTRUCTIONS_SUFFIX, resolver.resolveInstructionsSuffix(null));
        assertEquals(RealtimeVoiceConfigConsts.DEFAULT_WORKGROUP_INSTRUCTIONS, resolver.resolveDefaultInstructions(null));
    }

    @Test
    void platformStaticDefaultReturnsOnlyNonSecretValues() {
        assertNotNull(resolver.platformStaticDefault(
                com.bytedesk.core.system_config.enums.SystemConfigKeyEnum.AI_TTS_REALTIME_WS_URL));
        assertEquals(RealtimeVoiceConfigConsts.DEFAULT_INSTRUCTIONS_SUFFIX, resolver.platformStaticDefault(
                com.bytedesk.core.system_config.enums.SystemConfigKeyEnum.AI_TTS_REALTIME_INSTRUCTIONS_SUFFIX));
        assertNull(resolver.platformStaticDefault(
                com.bytedesk.core.system_config.enums.SystemConfigKeyEnum.AI_TTS_REALTIME_API_KEY));
    }

    @Test
    void allowedHostsDefaultsToOfficialHostWhenPropertyMissing() {
        assertEquals(1, resolver.allowedHosts().size());
        assertTrue(resolver.allowedHosts().contains("dashscope.aliyuncs.com"));
    }

    @Test
    void validatorRejectsInsecureOrMalformedUrls() {
        java.util.Set<String> set = new java.util.HashSet<>();
        set.add("dashscope.aliyuncs.com");

        assertNotNull(RealtimeVoiceWsUrlValidator.validate("http://dashscope.aliyuncs.com/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("ws://dashscope.aliyuncs.com/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com/x?model=a", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com/x#frag", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://user@dashscope.aliyuncs.com/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com:8443/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://1.2.3.4/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("relative/path", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate(" wss://dashscope.aliyuncs.com/x", set));
        assertNotNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com/x", java.util.Set.of()));
        assertNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com/api-ws/v1/realtime", set));
        assertNull(RealtimeVoiceWsUrlValidator.validate("wss://dashscope.aliyuncs.com:443/api-ws/v1/realtime", set));
    }
}
