package com.bytedesk.call.esl;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.bytedesk.call.config.CallSwitchEvent;

final class UserCallEventFilter {

    private static final int MAX_TRACKED_IDS = 512;
    private static final Set<String> ID_HEADERS = Set.of(
            "unique-id", "channel-call-uuid", "variable_uuid", "other-leg-unique-id",
            "variable_bridge_uuid", "variable_signal_bond", "bridge-a-unique-id", "bridge-b-unique-id",
            "bridge-a-uuid", "bridge-b-uuid", "variable_last_bridge_to");

    private final Map<String, LinkedHashSet<String>> idsByExtension = new LinkedHashMap<>();

    UserCallEventFilter(Set<String> extensions) {
        extensions.forEach(extension -> idsByExtension.put(extension, new LinkedHashSet<>()));
    }

    synchronized boolean mightMatch(CallSwitchEvent event) {
        return matches(event, idsByExtension.keySet(), false);
    }

    synchronized boolean accept(CallSwitchEvent event, Set<String> currentExtensions) {
        return matches(event, currentExtensions, true);
    }

    private boolean matches(CallSwitchEvent event, Set<String> currentExtensions, boolean track) {
        if (event.getHeaders() == null) {
            return false;
        }
        Set<String> ids = new LinkedHashSet<>();
        event.getHeaders().forEach((key, value) -> {
            if (key != null && value != null && ID_HEADERS.contains(key.toLowerCase(java.util.Locale.ROOT))
                    && !value.isBlank()) {
                ids.add(value.trim());
            }
        });
        boolean accepted = false;
        for (var entry : idsByExtension.entrySet()) {
            if (!currentExtensions.contains(entry.getKey())) {
                continue;
            }
            if (!EslEventStreamService.matchesExtension(event, Set.of(entry.getKey()))
                    && (!EslEventStreamService.isUserEvent(event) || ids.stream().noneMatch(entry.getValue()::contains))) {
                continue;
            }
            accepted = true;
            if (track) {
                entry.getValue().addAll(ids);
                while (entry.getValue().size() > MAX_TRACKED_IDS) {
                    entry.getValue().remove(entry.getValue().iterator().next());
                }
            }
        }
        return accepted;
    }
}
