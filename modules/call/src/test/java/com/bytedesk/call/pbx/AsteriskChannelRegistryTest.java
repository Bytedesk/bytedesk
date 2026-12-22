package com.bytedesk.call.pbx;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;

class AsteriskChannelRegistryTest {

    private final AsteriskChannelRegistry registry = new AsteriskChannelRegistry();

    @Test
    void resolvesKnownUniqueidToItsLatestChannelName() {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");
        registry.remember("1734500000.17", "PJSIP/6001-00000001<Renamed>");

        assertThat(registry.resolveChannel("1734500000.17")).contains("PJSIP/6001-00000001<Renamed>");
        assertThat(registry.resolveUniqueId("1734500000.17")).contains("1734500000.17");
    }

    @Test
    void aliasResolvesToTheRealUniqueidAndItsChannel() {
        registry.remember("1734500000.42", "PJSIP/6002-00000002");
        registry.alias("agent-leg-1", "1734500000.42");

        assertThat(registry.resolveUniqueId("agent-leg-1")).contains("1734500000.42");
        assertThat(registry.resolveChannel("agent-leg-1")).contains("PJSIP/6002-00000002");
        assertThat(registry.knows("agent-leg-1")).isTrue();
    }

    @Test
    void unknownIdIsUnresolvableSoCallersNeverSendRawIds() {
        assertThat(registry.knows("1734500000.99")).isFalse();
        assertThat(registry.resolveChannel("1734500000.99")).isEmpty();
        assertThat(registry.resolveChannel(null)).isEmpty();
        assertThat(registry.resolveChannel(" ")).isEmpty();
    }

    @Test
    void aliasWithoutChannelKnowledgeResolvesUniqueidButNotChannel() {
        registry.alias("agent-leg-2", "1734500000.7");

        assertThat(registry.resolveUniqueId("agent-leg-2")).contains("1734500000.7");
        // Bound but no channel name seen yet: must stay unresolvable for AMI actions.
        assertThat(registry.resolveChannel("agent-leg-2")).isEmpty();
    }

    @Test
    void forgetClearsChannelAndEveryAliasPointingAtIt() {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");
        registry.alias("agent-leg-1", "1734500000.17");
        registry.alias("agent-leg-alias", "1734500000.17");

        registry.forget("1734500000.17");

        assertThat(registry.knows("1734500000.17")).isFalse();
        assertThat(registry.knows("agent-leg-1")).isFalse();
        assertThat(registry.knows("agent-leg-alias")).isFalse();
        assertThat(registry.size()).isZero();
    }

    @Test
    void forgetAliasKeepsChannelKnowledgeForTheRealUniqueid() {
        registry.remember("1734500000.42", "PJSIP/6002-00000002");
        registry.alias("agent-leg-1", "1734500000.42");

        registry.forgetAlias("agent-leg-1");

        assertThat(registry.knows("agent-leg-1")).isFalse();
        assertThat(registry.resolveChannel("1734500000.42")).contains("PJSIP/6002-00000002");
    }

    @Test
    void blankInputsAreIgnored() {
        registry.remember(null, "x");
        registry.remember(" ", "x");
        registry.remember("u", null);
        registry.alias(null, "u");
        registry.alias("a", " ");

        assertThat(registry.size()).isZero();
        assertThat(registry.knows("a")).isFalse();
    }
}
