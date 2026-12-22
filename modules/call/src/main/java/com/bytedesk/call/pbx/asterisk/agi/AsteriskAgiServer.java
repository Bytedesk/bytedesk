/*
 * @Author: GitHub Copilot
 * @Date: 2026-12-18
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.call.pbx.asterisk.agi;

import java.io.IOException;
import java.net.InetAddress;

import org.asteriskjava.fastagi.AgiChannel;
import org.asteriskjava.fastagi.AgiException;
import org.asteriskjava.fastagi.AgiOperations;
import org.asteriskjava.fastagi.AgiRequest;
import org.asteriskjava.fastagi.AgiScript;
import org.asteriskjava.fastagi.DefaultAgiServer;
import org.asteriskjava.fastagi.MappingStrategy;

import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;
import com.bytedesk.call.pbx.asterisk.CallAsteriskProperties;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * FastAGI server for inbound Asterisk calls. Dialplan:
 * <pre>exten => _X.,1,AGI(agi://host:port/acd.agi)</pre>
 * The script resolves the tenant via {@link AgiInboundHandler} (trusted trunk/DID mapping)
 * and hands the channel to the ACD. Unknown/unmapped calls are hung up, never parked in a
 * default tenant. Access is restricted to the configured networks and optional token.
 */
@Slf4j
public class AsteriskAgiServer {

    public static final String SCRIPT_ACD = "acd.agi";

    private final CallAsteriskProperties properties;
    private final AgiInboundHandler inboundHandler;
    private final AsteriskChannelRegistry registry;
    private DefaultAgiServer server;

    public AsteriskAgiServer(CallAsteriskProperties properties, AgiInboundHandler inboundHandler,
            AsteriskChannelRegistry registry) {
        this.properties = properties;
        this.inboundHandler = inboundHandler;
        this.registry = registry;
    }

    @PostConstruct
    public void start() {
        CallAsteriskProperties.Agi agi = properties.getAgi();
        if (!agi.isEnabled()) {
            log.info("FastAGI server disabled");
            return;
        }
        server = new DefaultAgiServer();
        server.setPort(agi.getPort());
        try {
            server.setAddress(InetAddress.getByName(agi.getBind()));
        } catch (java.net.UnknownHostException ex) {
            throw new IllegalStateException("Invalid bytedesk.call.asterisk.agi.bind: " + agi.getBind(), ex);
        }
        server.setSocketReadTimeout(agi.getEnqueueTimeoutSeconds() * 1000);
        server.setMappingStrategy(new ScriptMappingStrategy());
        try {
            server.startup();
            log.info("FastAGI server listening on {}:{}", agi.getBind(), agi.getPort());
        } catch (IOException ex) {
            log.error("FastAGI server failed to start on {}:{}", agi.getBind(), agi.getPort(), ex);
            server = null;
        }
    }

    @PreDestroy
    public void stop() {
        if (server != null) {
            try {
                server.shutdown();
            } catch (RuntimeException ex) {
                log.debug("FastAGI shutdown ignored: {}", ex.getMessage());
            }
            server = null;
        }
    }

    public boolean isRunning() {
        return server != null;
    }

    /** Only the fixed {@link #SCRIPT_ACD} script is served; anything else is rejected. */
    private class ScriptMappingStrategy implements MappingStrategy {
        @Override
        public AgiScript determineScript(AgiRequest request, AgiChannel channel) {
            String script = request.getScript();
            if (!SCRIPT_ACD.equals(script)) {
                log.warn("FastAGI rejected unknown script '{}' from {}", script, request.getRemoteAddress());
                return null;
            }
            return new AcdAgiScript();
        }
    }

    /** Handles one inbound call: allow-list/token check, then {@link AgiInboundHandler}. */
    private class AcdAgiScript implements AgiScript {
        @Override
        public void service(AgiRequest request, AgiChannel channel) throws AgiException {
            InetAddress remote = request.getRemoteAddress();
            if (!isAllowed(remote)) {
                log.warn("FastAGI rejected client {} (not in allow-list)", remote);
                new AgiOperations(channel).hangup();
                return;
            }
            String token = properties.getAgi().getToken();
            if (token != null && !token.isBlank() && !token.equals(request.getParameter("token"))) {
                log.warn("FastAGI rejected call from {} (bad token)", remote);
                new AgiOperations(channel).hangup();
                return;
            }
            AgiOperations ops = new AgiOperations(channel);
            AgiInboundCall call = AgiInboundCall.builder()
                    .uniqueId(request.getUniqueId())
                    .channel(request.getChannel())
                    .callerIdNumber(request.getCallerIdNumber())
                    .callerIdName(request.getCallerIdName())
                    .destinationNumber(firstNonBlank(request.getDnid(), request.getExtension()))
                    .context(request.getContext())
                    .trunk(request.getParameter("trunk"))
                    .build();
            // Authoritative id→name binding straight from the PBX: the ACD addresses this leg by
            // Uniqueid and the adapter needs the name for AMI actions. Do not rely on the
            // NewChannel event having arrived before the AGI session (reconnect/replay gaps).
            if (registry != null) {
                registry.remember(call.getUniqueId(), call.getChannel());
            }
            AgiInboundHandler.Outcome outcome;
            try {
                outcome = inboundHandler.handle(call);
            } catch (RuntimeException ex) {
                log.error("FastAGI inbound handling failed uniqueId={}", call.getUniqueId(), ex);
                outcome = AgiInboundHandler.Outcome.FAILED;
            }
            switch (outcome) {
                case QUEUED -> {
                    // ACD now owns the channel via AMI; park it in the dialplan so the session ends
                    // without hanging up. The ACD redirects it to hold and bridges the agent later.
                    channel.setVariable("BYTEDESK_ACD_QUEUED", "1");
                    channel.setContext(properties.getAgi().getParkContext());
                    channel.setExtension(properties.getAgi().getCustomerParkExten());
                    channel.setPriority("1");
                }
                case UNAVAILABLE -> {
                    ops.verbose("bytedesk: no agent available", 1);
                    ops.hangup();
                }
                default -> ops.hangup();
            }
        }

        private boolean isAllowed(InetAddress remote) {
            var allowed = properties.getAgi().getAllowedNetworks();
            if (allowed == null || allowed.isEmpty()) {
                return true;
            }
            if (remote == null) {
                return false;
            }
            for (String cidr : allowed) {
                if (CidrMatcher.matches(cidr, remote)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    /** Minimal CIDR matcher (no external deps): supports single IP and a.b.c.d/len. */
    static final class CidrMatcher {
        private CidrMatcher() {
        }

        static boolean matches(String cidr, InetAddress addr) {
            if (cidr == null || cidr.isBlank()) {
                return false;
            }
            String c = cidr.trim();
            int slash = c.indexOf('/');
            try {
                byte[] net = InetAddress.getByName(slash < 0 ? c : c.substring(0, slash)).getAddress();
                int len = slash < 0 ? net.length * 8 : Integer.parseInt(c.substring(slash + 1));
                byte[] a = addr.getAddress();
                if (net.length != a.length) {
                    return false;
                }
                int full = len / 8, rem = len % 8;
                for (int i = 0; i < full; i++) {
                    if (net[i] != a[i]) {
                        return false;
                    }
                }
                if (rem != 0) {
                    int mask = 0xFF << (8 - rem);
                    return (net[full] & mask) == (a[full] & mask);
                }
                return true;
            } catch (Exception ex) {
                return false;
            }
        }
    }
}
