package com.bytedesk.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;

import com.bytedesk.core.constant.BytedeskConsts;

/**
 * 验证 I18nMessageHelper 能被容器装配，且抽取后的翻译/回退行为与原 Controller 私有方法一致。
 */
class I18nMessageHelperTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class, I18nMessageHelper.class);

    @Test
    void helperIsWiredBySpringWithMessageSource() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("用户", helper.localize("role.user", "User", Locale.SIMPLIFIED_CHINESE));
        });
    }

    @Test
    void localizeFallsBackToDefaultWhenKeyMissing() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("Nickname", helper.localize("missing.key", "Nickname", Locale.ENGLISH));
        });
    }

    @Test
    void localizeI18nKeyOnlyTranslatesPrefixedKeys() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("普通昵称", helper.localizeI18nKey("普通昵称", Locale.SIMPLIFIED_CHINESE));
            assertEquals("", helper.localizeI18nKey("  ", Locale.SIMPLIFIED_CHINESE));
            assertEquals("", helper.localizeI18nKey(null, Locale.SIMPLIFIED_CHINESE));
            assertEquals("用户", helper.localizeI18nKey("i18n.role.user", Locale.SIMPLIFIED_CHINESE));
        });
    }

    @Test
    void localizeValueSupportsPipeSeparatedArgs() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("你好 张三", helper.localizeValue("i18n.greet|张三", "hi", Locale.SIMPLIFIED_CHINESE));
            assertEquals("原文", helper.localizeValue("原文", "hi", Locale.SIMPLIFIED_CHINESE));
            assertEquals("hi", helper.localizeValue("", "hi", Locale.SIMPLIFIED_CHINESE));
        });
    }

    @Test
    void localizeActionValueAlsoTranslatesRoleNames() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("组织管理员, 用户", helper.localizeJoinedValues("ROLE_ADMIN, ROLE_USER", Locale.SIMPLIFIED_CHINESE));
            assertEquals("自定义角色", helper.localizeActionValue("自定义角色", Locale.SIMPLIFIED_CHINESE));
            assertEquals(BytedeskConsts.ROLE_NAME_PREFIX + "UNKNOWN",
                    helper.localizeActionValue("ROLE_UNKNOWN", Locale.SIMPLIFIED_CHINESE));
        });
    }

    @Test
    void booleanAndEnumValuesFallBackWhenNoEntry() {
        runner.run(context -> {
            I18nMessageHelper helper = context.getBean(I18nMessageHelper.class);
            assertEquals("", helper.localizeBoolean(null, "export.user.enabled.", Locale.ENGLISH));
            assertEquals("true", helper.localizeBoolean(true, "export.user.enabled.", Locale.ENGLISH));
            assertEquals("", helper.localizeEnumValue("", "export.user.sex.", Locale.ENGLISH));
            assertEquals("MALE", helper.localizeEnumValue("MALE", "export.user.sex.", Locale.ENGLISH));
            assertEquals("", helper.nullableToEmpty(null));
            assertEquals("x", helper.nullableToEmpty("x"));
        });
    }

    @Configuration
    static class TestConfig {

        @Bean
        ResourceBundleMessageSource messageSource() {
            ResourceBundleMessageSource source = new ResourceBundleMessageSource();
            source.setBasename("i18n-test-messages");
            source.setDefaultEncoding("UTF-8");
            return source;
        }
    }
}
