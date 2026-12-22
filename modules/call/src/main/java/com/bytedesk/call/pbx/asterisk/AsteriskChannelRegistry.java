/*
 * @Author: GitHub Copilot
 * @Date: 2026-12-21
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.call.pbx.asterisk;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.bytedesk.call.pbx.config.AsteriskProviderCondition;

/**
 * Resolves the identifiers the ACD uses (Asterisk {@code Uniqueid}, or the ACD's own
 * agent-leg id registered as an alias) to the <em>current channel name</em> that AMI
 * actions ({@code Bridge}, {@code Hangup}, {@code Redirect}, {@code SetVar}) require.
 * <p>
 * Channel names change on bridge/transfer (e.g. {@code PJSIP/6001-00000001} →
 * {@code PJSIP/6001-00000001} renamed to {@code Bridge/...}), so the registry is refreshed
 * from every channel-bearing AMI event and cleared on hangup. It is fed by
 * {@link AsteriskEventMapper} and read by {@link AsteriskChannelOperations}; a lookup miss
 * means the adapter cannot safely address the channel and must fail explicitly instead of
 * guessing with a raw Uniqueid.
 * <p>
 * Only active when the asterisk provider is selected (see {@link AsteriskProviderCondition}).
 */
@Component
@org.springframework.context.annotation.Conditional(AsteriskProviderCondition.class)
public class AsteriskChannelRegistry {

    /** Uniqueid → latest known channel name. */
    private final Map<String, String> channelByUniqueId = new ConcurrentHashMap<>();
    /** ACD agent-leg id (Originate ActionID) → real Asterisk Uniqueid of the originated leg. */
    private final Map<String, String> uniqueIdByAlias = new ConcurrentHashMap<>();

    /** Record the current name of a channel; also refreshes any alias pointing at it. */
    public void remember(String uniqueId, String channel) {
        if (uniqueId == null || uniqueId.isBlank() || channel == null || channel.isBlank()) {
            return;
        }
        channelByUniqueId.put(uniqueId, channel);
    }

    /** Bind an ACD-owned id (e.g. the agent-leg id used as Originate ActionID) to a real Uniqueid. */
    public void alias(String alias, String uniqueId) {
        if (alias == null || alias.isBlank() || uniqueId == null || uniqueId.isBlank()) {
            return;
        }
        uniqueIdByAlias.put(alias, uniqueId);
    }

    /** Forget a channel (hangup). Also drops aliases that pointed at it. */
    public void forget(String uniqueId) {
        if (uniqueId == null) {
            return;
        }
        channelByUniqueId.remove(uniqueId);
        uniqueIdByAlias.values().removeIf(uniqueId::equals);
    }

    /** Drop only the alias, keeping channel knowledge (e.g. after a failed originate). */
    public void forgetAlias(String alias) {
        if (alias != null) {
            uniqueIdByAlias.remove(alias);
        }
    }

    /** True when the id is a known Uniqueid or alias. */
    public boolean knows(String id) {
        return resolveUniqueId(id).isPresent();
    }

    /**
     * Resolve an ACD id to a real Asterisk Uniqueid: the id itself when it is a known channel,
     * otherwise the Uniqueid bound to it as an alias.
     */
    public Optional<String> resolveUniqueId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        if (channelByUniqueId.containsKey(id)) {
            return Optional.of(id);
        }
        return Optional.ofNullable(uniqueIdByAlias.get(id));
    }

    /**
     * Resolve an ACD id to the current channel name for AMI actions. Empty when the id is
     * neither a known Uniqueid nor a bound alias — callers must treat that as a failure,
     * never fall back to sending the raw id.
     */
    public Optional<String> resolveChannel(String id) {
        return resolveUniqueId(id).map(channelByUniqueId::get).filter(c -> c != null && !c.isBlank());
    }

    public int size() {
        return channelByUniqueId.size();
    }
}
