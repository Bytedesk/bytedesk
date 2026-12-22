package com.bytedesk.call.pbx.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.call.pbx.PbxChannelOperations;
import com.bytedesk.call.pbx.PbxProviderEnum;
import com.bytedesk.call.pbx.asterisk.AmiClient;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelOperations;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;
import com.bytedesk.call.pbx.asterisk.CallAsteriskProperties;
import com.bytedesk.call.pbx.asterisk.agi.AgiInboundHandler;
import com.bytedesk.call.pbx.asterisk.agi.AsteriskAgiServer;
import com.bytedesk.call.pbx.freeswitch.FreeswitchChannelOperations;

/**
 * Pins the provider truth table without booting the whole application:
 * <ul>
 *   <li>default / provider=freeswitch → no Asterisk beans, FreeSWITCH adapter when its switch is on;</li>
 *   <li>provider=asterisk + asterisk.enabled=true → Asterisk beans, no FreeSWITCH adapter;</li>
 *   <li>provider=asterisk but asterisk.enabled=false → nothing (same "no PBX" as before);</li>
 *   <li>invalid provider → startup fails instead of silently falling back.</li>
 * </ul>
 */
class CallPbxConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CallPbxConfig.class))
            // CallAsteriskProperties is a @Component (component-scanned in the real app); register it explicitly here.
            .withUserConfiguration(AdapterConfigs.class, com.bytedesk.call.pbx.asterisk.CallAsteriskProperties.class)
            .withPropertyValues("bytedesk.call.freeswitch.enabled=true", "spring.main.web-application-type=none");

    @Test
    void defaultProviderIsFreeSwitchAndNoAsteriskBeansExist() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(PbxProviderEnum.class)).isEqualTo(PbxProviderEnum.FREESWITCH);
            assertThat(ctx).doesNotHaveBean(AmiClient.class);
            assertThat(ctx).doesNotHaveBean(AsteriskChannelOperations.class);
            assertThat(ctx).doesNotHaveBean(AsteriskAgiServer.class);
        });
    }

    @Test
    void asteriskEnabledWithAsteriskProviderWiresOnlyAsterisk() {
        runner.withPropertyValues("bytedesk.call.provider=asterisk", "bytedesk.call.asterisk.enabled=true",
                        "bytedesk.call.asterisk.ami.username=u", "bytedesk.call.asterisk.ami.password=p")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(PbxProviderEnum.class)).isEqualTo(PbxProviderEnum.ASTERISK);
                    assertThat(ctx).hasSingleBean(AmiClient.class);
                    assertThat(ctx).hasSingleBean(AsteriskChannelOperations.class);
                    assertThat(ctx).hasSingleBean(AsteriskAgiServer.class);
                    assertThat(ctx).doesNotHaveBean(FreeswitchChannelOperations.class);
                    // exactly one PbxChannelOperations so the ACD cannot be wired to two PBXs
                    assertThat(ctx.getBeansOfType(PbxChannelOperations.class)).hasSize(1);
                });
    }

    @Test
    void asteriskProviderButDisabledMeansNoPbxAtAll() {
        runner.withPropertyValues("bytedesk.call.provider=asterisk", "bytedesk.call.asterisk.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(AmiClient.class);
                    assertThat(ctx).doesNotHaveBean(AsteriskChannelOperations.class);
                    assertThat(ctx).doesNotHaveBean(FreeswitchChannelOperations.class);
                    assertThat(ctx).doesNotHaveBean(PbxChannelOperations.class);
                });
    }

    @Test
    void invalidProviderFailsStartup() {
        runner.withPropertyValues("bytedesk.call.provider=kamailio")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class);
                });
    }

    @Test
    void asteriskEnabledWhileProviderIsFreeSwitchIsInert() {
        runner.withPropertyValues("bytedesk.call.provider=freeswitch", "bytedesk.call.asterisk.enabled=true",
                        "bytedesk.call.asterisk.ami.username=u", "bytedesk.call.asterisk.ami.password=p")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(AmiClient.class);
                    assertThat(ctx).doesNotHaveBean(AsteriskChannelOperations.class);
                });
    }

    /**
     * Mirrors the real {@code FreeswitchPbxConfig}/{@code AsteriskPbxConfig} without needing
     * EslService (which requires the Netty ESL client) or an AgiInboundHandler (enterprise module).
     * Network-touching lifecycle hooks are overridden to no-ops so the test never opens sockets.
     */
    @Configuration
    static class AdapterConfigs {

        @Bean
        @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix = "bytedesk.call.freeswitch", name = "enabled", havingValue = "true", matchIfMissing = false)
        @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix = "bytedesk.call", name = "provider", havingValue = "freeswitch", matchIfMissing = true)
        PbxChannelOperations freeswitchChannelOperations() {
            return new FreeswitchChannelOperations(null);
        }

        @Bean
        @org.springframework.context.annotation.Conditional(AsteriskProviderCondition.class)
        AsteriskChannelRegistry asteriskChannelRegistry() {
            return new AsteriskChannelRegistry();
        }

        @Bean
        @org.springframework.context.annotation.Conditional(AsteriskProviderCondition.class)
        AsteriskChannelOperations asteriskChannelOperations(AmiClient amiClient, CallAsteriskProperties p,
                AsteriskChannelRegistry registry) {
            return new AsteriskChannelOperations(amiClient, p, registry);
        }

        @Bean
        @org.springframework.context.annotation.Conditional(AsteriskProviderCondition.class)
        AmiClient amiClient(CallAsteriskProperties p) {
            return new AmiClient(p) {
                @jakarta.annotation.PostConstruct
                @Override
                public void start() {
                    // no-op: never opens a socket in tests
                }
            };
        }

        @Bean
        @org.springframework.context.annotation.Conditional(AsteriskProviderCondition.class)
        AsteriskAgiServer asteriskAgiServer(CallAsteriskProperties p, AsteriskChannelRegistry registry) {
            return new AsteriskAgiServer(p, call -> AgiInboundHandler.Outcome.UNMAPPED, registry) {
                @jakarta.annotation.PostConstruct
                @Override
                public void start() {
                    // no-op: never binds a port in tests
                }
            };
        }
    }
}
