package com.bytedesk.call.esl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.call.config.CallSwitchEvent;

class EslEventStreamUserFilterTest {

    @Test
    void matchesOnlyExactBoundExtensionOnCallEvents() {
        Set<String> extensions = Set.of("1101");
        assertTrue(EslEventStreamService.matchesExtension(event("CHANNEL_CREATE",
                Map.of("Caller-Destination-Number", "1101")), extensions));
        assertTrue(EslEventStreamService.matchesExtension(event("CHANNEL_ANSWER",
                Map.of("Channel-Presence-ID", "sip:1101@example.org")), extensions));
        assertFalse(EslEventStreamService.matchesExtension(event("CHANNEL_CREATE",
                Map.of("Caller-Destination-Number", "11010")), extensions));
        assertFalse(EslEventStreamService.matchesExtension(event("CUSTOM",
                Map.of("Caller-Destination-Number", "1101")), extensions));
    }

    @Test
    void userPayloadExcludesRawHeadersAndBody() {
        CallSwitchEvent event = new CallSwitchEvent("CHANNEL_CREATE", null,
                Map.of("Unique-ID", "call-1", "Caller-Destination-Number", "1101",
                        "variable_sip_password", "secret"), List.of("private body"));

        Map<String, Object> payload = EslEventStreamService.userPayload(event);

        assertEquals(Map.of("Unique-ID", "call-1", "Caller-Destination-Number", "1101"), payload.get("headers"));
        assertFalse(payload.containsKey("bodyLines"));
    }

    @Test
    void followsRelatedCallLegOnlyWhileBindingIsCurrent() {
        UserCallEventFilter filter = new UserCallEventFilter(Set.of("1101"));
        CallSwitchEvent own = event("CHANNEL_CREATE", Map.of(
                "Caller-Destination-Number", "1101", "Unique-ID", "own", "Other-Leg-Unique-ID", "peer"));
        CallSwitchEvent peer = event("CHANNEL_ANSWER", Map.of("Unique-ID", "peer"));
        CallSwitchEvent unrelated = event("CHANNEL_ANSWER", Map.of("Unique-ID", "other"));

        assertTrue(filter.accept(own, Set.of("1101")));
        assertTrue(filter.mightMatch(peer));
        assertTrue(filter.accept(peer, Set.of("1101")));
        assertFalse(filter.accept(unrelated, Set.of("1101")));
        assertFalse(filter.accept(peer, Set.of()));
    }

    @Test
    void streamSendsOnlyMatchingSanitizedEventsAndStopsAfterUnbinding() throws Exception {
        EslEventStreamService service = new EslEventStreamService();
        AtomicReference<Set<String>> current = new AtomicReference<>(Set.of("1101"));
        MvcResult response = MockMvcBuilders.standaloneSetup(new TestController(service, current))
                .build().perform(get("/test-stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted()).andReturn();

        service.onCallSwitchEvent(event("CHANNEL_CREATE", Map.of(
                "Caller-Destination-Number", "1102", "Unique-ID", "other")));
        service.onCallSwitchEvent(event("CHANNEL_CREATE", Map.of(
                "Caller-Destination-Number", "1101", "Unique-ID", "own", "variable_password", "secret")));
        current.set(Set.of());
        service.onCallSwitchEvent(event("CHANNEL_ANSWER", Map.of(
                "Caller-Destination-Number", "1101", "Unique-ID", "revoked")));

        String body = response.getResponse().getContentAsString();
        assertTrue(body.contains("\"Unique-ID\":\"own\""));
        assertFalse(body.contains("other"));
        assertFalse(body.contains("secret"));
        assertFalse(body.contains("revoked"));
    }

    private CallSwitchEvent event(String name, Map<String, String> headers) {
        return new CallSwitchEvent(name, null, headers, List.of());
    }

    @RestController
    static class TestController {
        private final EslEventStreamService service;
        private final AtomicReference<Set<String>> current;

        TestController(EslEventStreamService service, AtomicReference<Set<String>> current) {
            this.service = service;
            this.current = current;
        }

        @GetMapping(value = "/test-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() {
            return service.subscribeForUser(null, null, Set.of("1101"), current::get);
        }
    }
}
