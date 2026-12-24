package com.bytedesk.core.email_provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mail.javamail.JavaMailSender;

import com.aliyuncs.DefaultAcsClient;
import com.aliyuncs.dm.model.v20151123.SingleSendMailRequest;
import com.aliyuncs.profile.IClientProfile;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.email_template.EmailTemplateRepository;
import com.bytedesk.core.system_config.email.PlatformEmailConfigProvider;

class EmailSendServiceAliyunTest {

    private BytedeskProperties bind(Map<String, Object> values) {
        var source = new MapPropertySource("test", values);
        return new Binder(ConfigurationPropertySources.from(source))
                .bind("bytedesk", BytedeskProperties.class).get();
    }

    private EmailSendService service(BytedeskProperties properties) {
        var repository = mock(EmailTemplateRepository.class);
        when(repository.findByUid(anyString())).thenReturn(Optional.empty());
        return new EmailSendService(properties, repository,
                new StaticListableBeanFactory().getBeanProvider(PlatformEmailConfigProvider.class),
                mock(JavaMailSender.class));
    }

    @Test
    void sendsUsingBoundDirectMailConfiguration() throws Exception {
        var properties = bind(Map.of(
                "bytedesk.aliyun.region-id", "ap-southeast-1",
                "bytedesk.aliyun.access-key-id", "test-key",
                "bytedesk.aliyun.access-key-secret", "test-secret",
                "bytedesk.aliyun.direct-mail.account-name", "sender@example.com",
                "bytedesk.aliyun.direct-mail.from-alias", "Custom sender",
                "bytedesk.aliyun.direct-mail.address-type", "0",
                "bytedesk.aliyun.direct-mail.tag-name", "custom-tag",
                "bytedesk.aliyun.direct-mail.reply-to-address", "false"));
        assertEquals("test-key", properties.getAliyun().getAccessKeyId());
        assertEquals("test-secret", properties.getAliyun().getAccessKeySecret());

        try (var clients = mockConstruction(DefaultAcsClient.class, (client, context) -> {
            var profile = (IClientProfile) context.arguments().get(0);
            assertEquals("ap-southeast-1", profile.getRegionId());
        })) {
            assertTrue(service(properties)
                    .sendAliyunValidateCodeWithResult("recipient@example.com", "123456").isSuccess());
            var request = ArgumentCaptor.forClass(SingleSendMailRequest.class);
            verify(clients.constructed().getFirst()).getAcsResponse(request.capture());
            assertEquals("sender@example.com", request.getValue().getAccountName());
            assertEquals("Custom sender", request.getValue().getFromAlias());
            assertEquals(0, request.getValue().getAddressType());
            assertEquals("custom-tag", request.getValue().getTagName());
            assertEquals(false, request.getValue().getReplyToAddress());
            assertEquals("recipient@example.com", request.getValue().getToAddress());
            assertTrue(request.getValue().getHtmlBody().contains("123456"));
        }
    }

    @Test
    void preservesExistingRequestWhenDirectMailConfigurationIsAbsent() throws Exception {
        var properties = bind(Map.of(
                "bytedesk.aliyun.access-key-id", "test-key",
                "bytedesk.aliyun.access-key-secret", "test-secret"));

        try (var clients = mockConstruction(DefaultAcsClient.class, (client, context) -> {
            var profile = (IClientProfile) context.arguments().get(0);
            assertEquals("cn-hangzhou", profile.getRegionId());
        })) {
            assertTrue(service(properties)
                    .sendAliyunValidateCodeWithResult("recipient@example.com", "123456").isSuccess());
            var request = ArgumentCaptor.forClass(SingleSendMailRequest.class);
            verify(clients.constructed().getFirst()).getAcsResponse(request.capture());
            assertEquals("notify@register.weiyuai.cn", request.getValue().getAccountName());
            assertEquals("微语", request.getValue().getFromAlias());
            assertEquals(1, request.getValue().getAddressType());
            assertEquals("notify", request.getValue().getTagName());
            assertEquals(true, request.getValue().getReplyToAddress());
        }
    }

    @Test
    void omitsTagWhenConfiguredBlank() throws Exception {
        var properties = bind(Map.of(
                "bytedesk.aliyun.access-key-id", "test-key",
                "bytedesk.aliyun.access-key-secret", "test-secret",
                "bytedesk.aliyun.direct-mail.tag-name", " "));

        try (var clients = mockConstruction(DefaultAcsClient.class)) {
            assertTrue(service(properties)
                    .sendAliyunValidateCodeWithResult("recipient@example.com", "123456").isSuccess());
            var request = ArgumentCaptor.forClass(SingleSendMailRequest.class);
            verify(clients.constructed().getFirst()).getAcsResponse(request.capture());
            assertNull(request.getValue().getTagName());
        }
    }
}
