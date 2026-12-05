package com.bytedesk.core.rbac.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuthRequestTest {

    @Test
    void requestStringNeverContainsCredentialsOrUnstructuredDeviceData() {
        AuthRequest request = new AuthRequest();
        request.setUsername("test-user");
        request.setPassword("secret-password");
        request.setPasswordHash("secret-hash");
        request.setPasswordSalt("secret-salt");
        request.setCode("234567");
        request.setCaptchaCode("captcha-secret");
        request.setCaptchaUid("captcha-id-secret");
        request.setAccessToken("token-secret");
        request.setDevice("device-secret");
        request.setContent("inherited-secret");

        assertThat(request.toString()).contains("test-user")
                .doesNotContain("secret", "234567");
    }
}
