package com.bytedesk.ai.springai.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;

import io.micrometer.observation.Observation;

class LangfuseContentObservationFilterTest {

    private static ChatModelObservationContext chatContext(Prompt prompt, ChatResponse response) {
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(prompt)
                .provider(AiProvider.OLLAMA.value())
                .build();
        if (response != null) {
            context.setResponse(response);
        }
        return context;
    }

    @Test
    void addsPromptAndCompletionAsGenAiAttributes() {
        Prompt prompt = new Prompt(new UserMessage("hello langfuse"));
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage("hi there"))));
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        Observation.Context mapped = filter.map(chatContext(prompt, response));

        assertEquals("[user]: hello langfuse", mapped.get(LangfuseContentObservationFilter.PROMPT_KEY));
        assertEquals("hi there", mapped.get(LangfuseContentObservationFilter.COMPLETION_KEY));
    }

    @Test
    void omitsCompletionKeyWhenResponseAbsent() {
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        Observation.Context mapped = filter.map(chatContext(new Prompt(new UserMessage("q")), null));

        assertEquals("[user]: q", mapped.get(LangfuseContentObservationFilter.PROMPT_KEY));
        assertNull(mapped.get(LangfuseContentObservationFilter.COMPLETION_KEY));
    }

    @Test
    void addsToolArgumentsAndResult() {
        ToolCallingObservationContext context = ToolCallingObservationContext.builder()
                .toolDefinition(new DefaultToolDefinition("lookup", "lookup", "lookup tool"))
                .toolCallArguments("{\"city\":\"shanghai\"}")
                .toolCallResult("sunny")
                .build();
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        Observation.Context mapped = filter.map(context);

        assertEquals("{\"city\":\"shanghai\"}", mapped.get(LangfuseContentObservationFilter.TOOL_ARGS_KEY));
        assertEquals("sunny", mapped.get(LangfuseContentObservationFilter.TOOL_RESULT_KEY));
        // 同时写入 Spring AI 官方同名键，便于通用后端识别
        assertEquals("{\"city\":\"shanghai\"}", mapped.get(LangfuseContentObservationFilter.SPRING_AI_TOOL_ARGS_KEY));
        assertEquals("sunny", mapped.get(LangfuseContentObservationFilter.SPRING_AI_TOOL_RESULT_KEY));
    }

    @Test
    void leavesUnrelatedContextsUntouched() {
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        Observation.Context mapped = filter.map(new Observation.Context());

        assertEquals(0, mapped.getAllKeyValues().stream().count());
    }

    @Test
    void truncatesOversizedContentAndRecordsTruncation() {
        String huge = "x".repeat(20_000);
        Prompt prompt = new Prompt(new UserMessage(huge));
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        String value = (String) filter.map(chatContext(prompt, null))
                .get(LangfuseContentObservationFilter.PROMPT_KEY);

        // 序列化后 "[user]: " 前缀 8 字符，总长 20008，截断到 16000 → 截掉 4008 字符
        assertTrue(value.endsWith("...[truncated 4008 chars]"), value.substring(value.length() - 40));
        assertEquals(LangfuseContentObservationFilter.MAX_CONTENT_LENGTH + "...[truncated 4008 chars]".length(),
                value.length());
    }

    @Test
    void ignoresBlankAndNullAssistantMessages() {
        Prompt prompt = new Prompt(new UserMessage("   "), new AssistantMessage("   "));
        LangfuseContentObservationFilter filter = new LangfuseContentObservationFilter();

        Observation.Context mapped = filter.map(chatContext(prompt, null));

        assertNull(mapped.get(LangfuseContentObservationFilter.PROMPT_KEY));
    }

    @Test
    void serializePromptUsesMessageTypeValue() {
        Prompt prompt = new Prompt(new UserMessage("a"), new AssistantMessage("b"));
        assertEquals("[user]: a\n[assistant]: b", LangfuseContentObservationFilter.serializePrompt(prompt));
    }
}
