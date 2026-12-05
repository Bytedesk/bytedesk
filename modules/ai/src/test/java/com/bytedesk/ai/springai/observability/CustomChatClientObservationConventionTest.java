package com.bytedesk.ai.springai.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.observation.ChatClientObservationContext;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

/**
 * 验证 CustomChatClientObservationConvention 输出 Spring AI 官方文档定义的高基数键
 * （spring.ai.chat.client.advisors / tool.names），便于 Langfuse 等 tracing 后端查看链路与工具。
 */
class CustomChatClientObservationConventionTest {

    private final CustomChatClientObservationConvention convention = new CustomChatClientObservationConvention();

    private static ChatClientObservationContext context(Prompt prompt, List<Advisor> advisors) {
        return ChatClientObservationContext.builder()
                .request(new ChatClientRequest(prompt, Map.of()))
                .advisors(advisors)
                .build();
    }

    private static String value(KeyValues kv, String key) {
        for (KeyValue k : kv) {
            if (k.getKey().equals(key)) {
                return k.getValue();
            }
        }
        return null;
    }

    @Test
    void emitsAdvisorNamesFromContext() {
        Prompt prompt = new Prompt(new UserMessage("hi"));

        KeyValues kv = convention.getHighCardinalityKeyValues(
                context(prompt, List.of(new MemoryAdvisorStub(), new SafeGuardAdvisorStub())));

        assertEquals("memory,safe_guard", value(kv, "spring.ai.chat.client.advisors"));
    }

    @Test
    void fallsBackToSimpleClassNameWhenAdvisorNameBlank() {
        Prompt prompt = new Prompt(new UserMessage("hi"));

        KeyValues kv = convention.getHighCardinalityKeyValues(
                context(prompt, List.of(new UnnamedAdvisorStub())));

        assertEquals("UnnamedAdvisorStub", value(kv, "spring.ai.chat.client.advisors"));
    }

    @Test
    void omitsAdvisorKeyWhenNone() {
        KeyValues kv = convention.getHighCardinalityKeyValues(
                context(new Prompt(new UserMessage("hi")), List.of()));

        assertEquals(null, value(kv, "spring.ai.chat.client.advisors"));
    }

    @Test
    void emitsToolNamesFromToolCallbacksDeduplicated() {
        OllamaChatOptions options = OllamaChatOptions.builder()
                .toolCallbacks(new StubToolCallback("lookup"), new StubToolCallback("extra"), new StubToolCallback("lookup"))
                .build();
        Prompt prompt = new Prompt(new UserMessage("hi"), options);

        KeyValues kv = convention.getHighCardinalityKeyValues(context(prompt, List.of()));

        assertEquals("lookup,extra", value(kv, "spring.ai.chat.client.tool.names"));
    }

    @Test
    void omitsToolNamesKeyWhenNoTools() {
        OllamaChatOptions options = OllamaChatOptions.builder().build();
        KeyValues kv = convention.getHighCardinalityKeyValues(
                context(new Prompt(new UserMessage("hi"), options), List.of()));

        assertEquals(null, value(kv, "spring.ai.chat.client.tool.names"));
    }

    @Test
    void keepsExistingKeysIntact() {
        Prompt prompt = new Prompt(new UserMessage("hi"));
        KeyValues low = convention.getLowCardinalityKeyValues(context(prompt, List.of()));

        assertEquals("framework", value(low, "gen_ai.operation.name"));
        assertEquals("spring_ai", value(low, "gen_ai.system"));
        assertTrue(value(low, "spring.ai.chat.client.stream") != null);
        assertFalse(low.stream().anyMatch(k -> k.getKey().equals("spring.ai.chat.client.advisors")),
                "advisors must be high-cardinality only");
    }

    // --- helpers ---

    /** 具名 Advisor 桩：convention 优先取 getName()，这里用确定性的名称断言。 */
    static final class MemoryAdvisorStub implements Advisor {
        @Override
        public int getOrder() {
            return 0;
        }

        @Override
        public String getName() {
            return "memory";
        }
    }

    static final class SafeGuardAdvisorStub implements Advisor {
        @Override
        public int getOrder() {
            return 0;
        }

        @Override
        public String getName() {
            return "safe_guard";
        }
    }

    /** getName 为空的 Advisor：应回退到类简单名。 */
    static final class UnnamedAdvisorStub implements Advisor {
        @Override
        public int getOrder() {
            return 0;
        }

        @Override
        public String getName() {
            return null;
        }
    }

    /** 最小 ToolCallback 桩，仅需 getToolDefinition().name()。 */
    static final class StubToolCallback implements ToolCallback {
        private final String name;

        StubToolCallback(String name) {
            this.name = name;
        }

        @Override
        public org.springframework.ai.tool.definition.ToolDefinition getToolDefinition() {
            return new DefaultToolDefinition(name, "stub", "stub");
        }

        @Override
        public String call(String toolInput) {
            return "ok";
        }
    }
}
