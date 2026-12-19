package com.bytedesk.call.pbx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.call.pbx.config.CallPbxConfig;

/**
 * Guards against registering {@link CallPbxProperties} twice: component scan plus
 * {@code @EnableConfigurationProperties} produced two beans of the same type and broke
 * {@code CallPbxConfig#callPbxProvider} at startup.
 */
class CallPbxBeanWiringTest {

    @Configuration
    @ComponentScan(basePackages = "com.bytedesk.call.pbx")
    static class ScanConfig {
    }

    @Test
    void exactlyOneCallPbxPropertiesBeanWhenComponentScanned() {
        new ApplicationContextRunner()
                .withUserConfiguration(ScanConfig.class, CallPbxConfig.class)
                .withPropertyValues("bytedesk.call.provider=asterisk")
                .run(context -> {
                    assertEquals(1, context.getBeansOfType(CallPbxProperties.class).size(),
                            "CallPbxProperties must be registered exactly once");
                    assertNotNull(context.getBean(PbxProviderEnum.class));
                    assertEquals(PbxProviderEnum.ASTERISK, context.getBean(PbxProviderEnum.class));
                });
    }

    @Test
    void defaultsToFreeswitchWhenProviderUnset() {
        new ApplicationContextRunner()
                .withUserConfiguration(ScanConfig.class, CallPbxConfig.class)
                .run(context -> assertEquals(PbxProviderEnum.FREESWITCH, context.getBean(PbxProviderEnum.class)));
    }
}
