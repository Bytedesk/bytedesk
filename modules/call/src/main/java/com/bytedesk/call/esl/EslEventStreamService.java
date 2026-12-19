package com.bytedesk.call.esl;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.call.config.CallSwitchEvent;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@ConditionalOnProperty(prefix = "bytedesk.call.freeswitch", name = "enabled", havingValue = "true", matchIfMissing = false)
public class EslEventStreamService {

    private static final long SSE_TIMEOUT_MS = 0L;
    private static final int MAX_BUFFER_SIZE = 500;
    private static final Set<String> USER_EVENTS = Set.of("CHANNEL_CREATE", "CHANNEL_ANSWER", "CHANNEL_BRIDGE",
            "CHANNEL_HANGUP", "CHANNEL_HANGUP_COMPLETE", "CHANNEL_DESTROY", "CHANNEL_CALLSTATE", "CHANNEL_STATE");
    private static final Set<String> EXTENSION_HEADERS = Set.of(
            "caller-destination-number", "caller-callee-id-number", "variable_dialed_extension",
            "variable_sip_req_user", "variable_sip_to_user", "channel-presence-id", "variable_presence_id",
            "presence_id", "caller-caller-id-number", "caller-username", "variable_sip_auth_username",
            "variable_sip_from_user", "variable_caller_id_number", "variable_effective_caller_id_number");
    private static final Set<String> USER_HEADERS = Set.of(
            "unique-id", "channel-call-uuid", "variable_uuid", "other-leg-unique-id", "variable_bridge_uuid",
            "variable_signal_bond", "bridge-a-unique-id", "bridge-b-unique-id", "bridge-a-uuid", "bridge-b-uuid",
            "variable_last_bridge_to", "caller-destination-number", "caller-callee-id-number",
            "variable_dialed_extension", "variable_sip_req_user", "variable_sip_to_user", "channel-presence-id",
            "variable_presence_id", "presence_id", "caller-caller-id-number", "caller-username",
            "variable_sip_auth_username", "variable_sip_from_user", "variable_caller_id_number",
            "variable_effective_caller_id_number", "caller-orig-caller-id-number", "caller-caller-id-name",
            "answer-state", "channel-call-state", "channel-state", "presence-call-info-state", "status",
            "acd_queue_entry_uid", "variable_acd_queue_entry_uid", "hotline_queue_uid", "variable_hotline_queue_uid",
            "hotline_queue_name", "variable_hotline_queue_name", "acd_agent_uid", "variable_acd_agent_uid",
            "acd_customer_uuid", "variable_acd_customer_uuid", "acd_agent_extension", "variable_acd_agent_extension");

    private final Object bufferLock = new Object();
    private final Deque<CallSwitchEvent> eventBuffer = new ArrayDeque<>();
    private final CopyOnWriteArrayList<EmitterRegistration> emitters = new CopyOnWriteArrayList<>();

    @EventListener
    public void onCallSwitchEvent(CallSwitchEvent event) {
        if (event == null) {
            return;
        }
        synchronized (bufferLock) {
            eventBuffer.addLast(event);
            while (eventBuffer.size() > MAX_BUFFER_SIZE) {
                eventBuffer.pollFirst();
            }
        }
        broadcast(event);
    }

    public SseEmitter subscribe(String eventName, String eventSubclass) {
        return subscribe(eventName, eventSubclass, null, null);
    }

    public SseEmitter subscribeForUser(String eventName, String eventSubclass, Set<String> extensions,
            Supplier<Set<String>> currentExtensions) {
        return subscribe(eventName, eventSubclass, Set.copyOf(extensions), currentExtensions);
    }

    private SseEmitter subscribe(String eventName, String eventSubclass, Set<String> extensions,
            Supplier<Set<String>> currentExtensions) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        EmitterRegistration registration = new EmitterRegistration(
                emitter,
                normalize(eventName),
                normalize(eventSubclass), extensions == null ? null : new UserCallEventFilter(extensions),
                currentExtensions);

        emitters.add(registration);
        emitter.onCompletion(() -> emitters.remove(registration));
        emitter.onTimeout(() -> emitters.remove(registration));
        emitter.onError(ex -> emitters.remove(registration));

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("connected", true, "message", "esl event stream connected")));
        } catch (IOException ex) {
            emitters.remove(registration);
            throw new IllegalStateException("无法建立ESL事件SSE连接", ex);
        }
        return emitter;
    }

    public List<CallSwitchEvent> recentEvents(int limit, String eventName, String eventSubclass) {
        int safeLimit = Math.max(1, Math.min(limit, MAX_BUFFER_SIZE));
        String normalizedName = normalize(eventName);
        String normalizedSubclass = normalize(eventSubclass);

        List<CallSwitchEvent> snapshot;
        synchronized (bufferLock) {
            snapshot = new ArrayList<>(eventBuffer);
        }

        List<CallSwitchEvent> filtered = new ArrayList<>();
        for (int i = snapshot.size() - 1; i >= 0 && filtered.size() < safeLimit; i--) {
            CallSwitchEvent event = snapshot.get(i);
            if (matches(event, normalizedName, normalizedSubclass)) {
                filtered.add(event);
            }
        }
        return filtered;
    }

    public Map<String, Object> streamState() {
        int bufferSize;
        synchronized (bufferLock) {
            bufferSize = eventBuffer.size();
        }
        return Map.of(
                "emitters", emitters.size(),
                "bufferSize", bufferSize,
                "bufferLimit", MAX_BUFFER_SIZE
        );
    }

    private void broadcast(CallSwitchEvent event) {
        for (EmitterRegistration registration : emitters) {
            if (!matches(event, registration.eventName(), registration.eventSubclass())) {
                continue;
            }
            try {
                Object payload = event;
                if (registration.userFilter() != null) {
                    if (!registration.userFilter().mightMatch(event)) {
                        continue;
                    }
                    if (!registration.userFilter().accept(event, registration.currentExtensions().get())) {
                        continue;
                    }
                    payload = userPayload(event);
                }
                registration.emitter().send(
                        SseEmitter.event()
                                .name("esl-event")
                                .data(payload)
                );
            } catch (IOException ex) {
                emitters.remove(registration);
                log.debug("移除失效SSE订阅: {}", ex.getMessage());
            } catch (RuntimeException ex) {
                emitters.remove(registration);
                registration.emitter().completeWithError(ex);
                log.warn("ESL用户事件流过滤失败，已关闭订阅", ex);
            }
        }
    }

    static boolean matchesExtension(CallSwitchEvent event, Set<String> extensions) {
        if (!isUserEvent(event)
                || event.getHeaders() == null || extensions == null || extensions.isEmpty()) {
            return false;
        }
        return event.getHeaders().entrySet().stream()
                .filter(entry -> entry.getKey() != null
                        && EXTENSION_HEADERS.contains(entry.getKey().toLowerCase(Locale.ROOT)))
                .map(entry -> extensionNumber(entry.getValue()))
                .anyMatch(extensions::contains);
    }

    static boolean isUserEvent(CallSwitchEvent event) {
        return event.getEventName() != null && USER_EVENTS.contains(event.getEventName().toUpperCase(Locale.ROOT));
    }

    private static String extensionNumber(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String number = value.trim();
        if (number.regionMatches(true, 0, "sip:", 0, 4)) {
            number = number.substring(4);
        }
        int at = number.indexOf('@');
        return at >= 0 ? number.substring(0, at) : number;
    }

    static Map<String, Object> userPayload(CallSwitchEvent event) {
        Map<String, String> headers = new LinkedHashMap<>();
        event.getHeaders().forEach((key, value) -> {
            if (key != null && value != null && USER_HEADERS.contains(key.toLowerCase(Locale.ROOT))) {
                headers.put(key, value);
            }
        });
        return Map.of("eventName", event.getEventName(), "headers", headers, "receivedAt", event.getReceivedAt());
    }

    private boolean matches(CallSwitchEvent event, String eventName, String eventSubclass) {
        boolean nameMatches = eventName == null || Objects.equals(eventName, normalize(event.getEventName()));
        boolean subclassMatches = eventSubclass == null || Objects.equals(eventSubclass, normalize(event.getEventSubclass()));
        return nameMatches && subclassMatches;
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record EmitterRegistration(SseEmitter emitter, String eventName, String eventSubclass,
            UserCallEventFilter userFilter, Supplier<Set<String>> currentExtensions) {
    }
}
