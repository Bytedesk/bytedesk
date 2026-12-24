package com.bytedesk.core.config.properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MapPropertySource;

/**
 * 固定验证码开关（bytedesk.admin.validate-code-enabled）绑定与判定单测。
 */
class BytedeskPropertiesValidateCodeTest {

    private BytedeskProperties bind(Map<String, Object> properties) {
        var source = new MapPropertySource("properties", properties);
        return new Binder(ConfigurationPropertySources.from(source))
                .bind("bytedesk", BytedeskProperties.class).get();
    }

    private BytedeskProperties bindWithSwitch(String enabled) {
        return bind(Map.of(
                "bytedesk.admin.email", "admin@email.com",
                "bytedesk.admin.mobile", "13345678000",
                "bytedesk.admin.mobile-whitelist", "18888888000",
                "bytedesk.admin.email-whitelist", "100@email.com",
                "bytedesk.admin.validate-code", "123456",
                "bytedesk.admin.validate-code-enabled", enabled));
    }

    @Test
    void switchDefaultsToEnabledWhenNotConfigured() {
        var properties = new BytedeskProperties();
        assertTrue(properties.isValidateCodeEnabled());
        assertTrue(properties.getAdmin().getValidateCodeEnabled());
    }

    @Test
    void switchDefaultsToEnabledWhenAdminNotBound() {
        // 仅绑定非 admin 配置，admin 节为 null 时开关也应安全地视为开启
        var properties = bind(Map.of("bytedesk.organization.name", "demo"));
        assertTrue(properties.isValidateCodeEnabled());
    }

    @Test
    void enabledUsesFixedCodeForWhitelistAndAdmin() {
        var properties = bindWithSwitch("true");

        assertTrue(properties.isValidateCodeEnabled());
        assertEquals("123456", properties.getValidateCode());
        assertTrue(properties.isFixedCodeReceiver("18888888000"));   // mobile whitelist
        assertTrue(properties.isFixedCodeReceiver("100@email.com"));  // email whitelist
        assertTrue(properties.isFixedCodeReceiver("13345678000"));    // admin mobile
        assertTrue(properties.isFixedCodeReceiver("admin@email.com")); // admin email
        assertFalse(properties.isFixedCodeReceiver("13900000000"));
        assertFalse(properties.isFixedCodeReceiver(null));
    }

    @Test
    void disabledNeverUsesFixedCodeButKeepsWhitelistIntact() {
        var properties = bindWithSwitch("false");

        assertFalse(properties.isValidateCodeEnabled());
        // 白名单本身仍然保留（其余用途不受影响），但固定验证码判定全部为 false
        assertEquals(List.of("18888888000"), properties.getMobileWhitelist());
        assertEquals(List.of("100@email.com"), properties.getEmailWhitelist());
        assertTrue(properties.isInWhitelist("18888888000"));
        assertTrue(properties.isAdminIdentifier("admin@email.com"));
        assertFalse(properties.isFixedCodeReceiver("18888888000"));
        assertFalse(properties.isFixedCodeReceiver("100@email.com"));
        assertFalse(properties.isFixedCodeReceiver("13345678000"));
        assertFalse(properties.isFixedCodeReceiver("admin@email.com"));
    }

    @Test
    void fixedCodeReceiverTreatsNullIdentifierSafely() {
        var properties = bindWithSwitch("true");
        assertFalse(properties.isFixedCodeReceiver(null));
        assertFalse(properties.isFixedCodeReceiver(""));
    }
}
