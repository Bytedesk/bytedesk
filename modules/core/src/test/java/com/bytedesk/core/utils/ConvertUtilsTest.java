package com.bytedesk.core.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.modelmapper.ModelMapper;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.config.properties.BytedeskPropertiesResponse;

class ConvertUtilsTest {

    @Test
    void scanLoginIsNotAdvertisedWhileLegacyEndpointIsDisabled() {
        BytedeskProperties properties = new BytedeskProperties();
        properties.getCustom().setLoginScanEnable(true);
        BytedeskPropertiesResponse response = new BytedeskPropertiesResponse();
        response.setCustom(new BytedeskPropertiesResponse.Custom());
        ModelMapper mapper = mock(ModelMapper.class);
        when(mapper.map(properties, BytedeskPropertiesResponse.class)).thenReturn(response);

        try (MockedStatic<ApplicationContextHolder> context = mockStatic(ApplicationContextHolder.class)) {
            context.when(() -> ApplicationContextHolder.getBean(ModelMapper.class)).thenReturn(mapper);
            assertFalse(ConvertUtils.convertToBytedeskPropertiesResponse(properties).getCustom().getLoginScanEnable());
            assertTrue(response.getCustom().getLoginScanV2Enable());
        }
    }
}
