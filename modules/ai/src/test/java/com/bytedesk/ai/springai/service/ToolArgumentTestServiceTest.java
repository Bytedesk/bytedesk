package com.bytedesk.ai.springai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import com.bytedesk.ai.springai.tool.WeatherService;

class ToolArgumentTestServiceTest {

    private final ToolArgumentTestService service = new ToolArgumentTestService(
            new DefaultListableBeanFactory().getBeanProvider(ChatModel.class), new WeatherService(null));

    @Test
    @SuppressWarnings("unchecked")
    void schemaExposesInjectedAgentThinkingParameters() {
        Map<String, Object> result = service.schema();

        assertEquals("AgentThinking", result.get("argumentType"));
        List<Map<String, Object>> tools = (List<Map<String, Object>>) result.get("tools");
        assertEquals(1, tools.size());

        String inputSchema = String.valueOf(tools.get(0).get("inputSchema"));
        assertTrue(inputSchema.contains("innerThought"), inputSchema);
        assertTrue(inputSchema.contains("confidence"), inputSchema);
        assertTrue(inputSchema.contains("memoryNotes"), inputSchema);
        assertTrue(inputSchema.contains("city"), inputSchema);
    }

    @Test
    void sessionReturnsEmptyForUnknownConversation() {
        Map<String, Object> result = service.session("unknown-conversation");

        assertEquals("unknown-conversation", result.get("conversationId"));
        assertEquals(0, result.get("messageCount"));
        assertEquals(List.of(), result.get("messages"));
    }

}
