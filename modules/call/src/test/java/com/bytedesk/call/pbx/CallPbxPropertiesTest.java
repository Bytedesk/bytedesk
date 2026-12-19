package com.bytedesk.call.pbx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CallPbxPropertiesTest {

    @Test
    void providerDefaultsToFreeSwitch() {
        CallPbxProperties p = new CallPbxProperties();
        assertThat(p.getProvider()).isEqualTo("freeswitch");
        assertThat(p.isFreeSwitch()).isTrue();
        assertThat(p.isAsterisk()).isFalse();
        assertThat(p.providerEnum()).isEqualTo(PbxProviderEnum.FREESWITCH);
    }

    @Test
    void asteriskIsSelectedCaseInsensitively() {
        CallPbxProperties p = new CallPbxProperties();
        p.setProvider(" Asterisk ");
        assertThat(p.isAsterisk()).isTrue();
        assertThat(p.providerEnum()).isEqualTo(PbxProviderEnum.ASTERISK);
    }

    @Test
    void invalidProviderFailsFastInsteadOfFallingBack() {
        CallPbxProperties p = new CallPbxProperties();
        p.setProvider("kamailio");
        assertThatThrownBy(p::providerEnum).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("kamailio");
    }
}
