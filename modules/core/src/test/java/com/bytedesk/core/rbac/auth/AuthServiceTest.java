package com.bytedesk.core.rbac.auth;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.rbac.organization.OrganizationRepository;
import com.bytedesk.core.rbac.token.TokenRepository;
import com.bytedesk.core.rbac.user.UserDetailsImpl;
import com.bytedesk.core.rbac.user.UserDetailsServiceImpl;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserDetailsServiceImpl userDetailsService;

    @Mock
    private ModelMapper modelMapper;

    @Mock
    private TokenRepository tokenRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private UidUtils uidUtils;

    @Mock
    private BCryptPasswordEncoder passwordEncoder;

    @Mock
    private BytedeskProperties bytedeskProperties;

    @InjectMocks
    private AuthService authService;

    @Test
    void authenticateWithPlainPasswordReturnsNullWhenUsernameDoesNotExist() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setUsername("100@email.com");
        authRequest.setPlatform("BYTEDESK");
        authRequest.setPassword("secret");

        when(userDetailsService.loadUserByUsernameAndPlatform("100@email.com", "BYTEDESK"))
                .thenThrow(new UsernameNotFoundException("username 100@email.com is not found"));

        Authentication authentication = authService.authenticateWithPlainPassword(authRequest);

        assertNull(authentication);
    }

    @Test
    void authenticateWithPasswordHashReturnsNullWhenUsernameDoesNotExist() {
        AuthRequest authRequest = new AuthRequest();
        authRequest.setUsername("100@email.com");
        authRequest.setPlatform("BYTEDESK");
        authRequest.setPasswordHash("encrypted");
        authRequest.setPasswordSalt("salt");

        when(userDetailsService.loadUserByUsernameAndPlatform("100@email.com", "BYTEDESK"))
                .thenThrow(new UsernameNotFoundException("username 100@email.com is not found"));

        Authentication authentication = authService.authenticateWithPasswordHash(authRequest);

        assertNull(authentication);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requireUserReturnsCurrentUserWhenLoggedIn() {
        UserEntity user = login("owner-uid", UserEntity.builder().uid("owner-uid").build());

        assertSame(user, authService.requireUser());
    }

    @Test
    void requireUserThrows401WhenAnonymous() {
        // 未登录/匿名访问：principal 是字符串 anonymousUser，getUser() 返回 null
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymousUser", null, java.util.List.of()));

        ApiException ex = assertThrows(ApiException.class, authService::requireUser);
        assertEquals(401, ex.status());
        assertEquals("LOGIN_REQUIRED", ex.code());
    }

    @Test
    void requireUserThrows401WhenNoAuthentication() {
        ApiException ex = assertThrows(ApiException.class, authService::requireUser);
        assertEquals(401, ex.status());
    }

    @Test
    void requireUserThrows401WhenUidIsBlank() {
        login("owner-uid", UserEntity.builder().uid("  ").build());

        ApiException ex = assertThrows(ApiException.class, authService::requireUser);
        assertEquals(401, ex.status());
    }

    /** 模拟 Bearer 登录态：principal 为 UserDetailsImpl，经 modelMapper 映射为 UserEntity（与 getUser() 真实路径一致） */
    private UserEntity login(String uid, UserEntity mapped) {
        UserDetailsImpl principal = mock(UserDetailsImpl.class);
        when(modelMapper.map(principal, UserEntity.class)).thenReturn(mapped);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        return mapped;
    }
}