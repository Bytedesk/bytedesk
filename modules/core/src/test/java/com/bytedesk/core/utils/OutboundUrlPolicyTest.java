package com.bytedesk.core.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;

import org.junit.jupiter.api.Test;

class OutboundUrlPolicyTest {

    @Test
    void acceptsAbsoluteHttpUrlsWithoutCredentials() {
        assertThat(OutboundUrlPolicy.validateUrl("https://example.com/articles?id=1").getHost())
                .isEqualTo("example.com");
    }

    @Test
    void rejectsUnsupportedSchemesAndCredentialBearingUrls() {
        assertThatThrownBy(() -> OutboundUrlPolicy.validateUrl("file:///etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OutboundUrlPolicy.validateUrl("https://user:secret@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsPrivateAndSpecialPurposeAddresses() throws Exception {
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("10.0.0.1"))).isFalse();
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("100.64.0.1"))).isFalse();
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("192.0.2.1"))).isFalse();
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("2001:db8::1"))).isFalse();
    }

    @Test
    void allowsGloballyRoutableAddresses() throws Exception {
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("8.8.8.8"))).isTrue();
        assertThat(OutboundUrlPolicy.isPublicAddress(InetAddress.getByName("2001:4860:4860::8888"))).isTrue();
    }

    @Test
    void rejectsDnsNamesResolvingToLoopback() {
        assertThatThrownBy(() -> OutboundUrlPolicy.resolvePublicAddresses("localhost"))
                .isInstanceOf(java.net.UnknownHostException.class);
    }
}
