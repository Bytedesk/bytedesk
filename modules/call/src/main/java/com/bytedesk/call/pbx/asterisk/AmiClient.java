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
package com.bytedesk.call.pbx.asterisk;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.asteriskjava.manager.AuthenticationFailedException;
import org.asteriskjava.manager.DefaultManagerConnection;
import org.asteriskjava.manager.EventTimeoutException;
import org.asteriskjava.manager.ManagerConnection;
import org.asteriskjava.manager.ManagerEventListener;
import org.asteriskjava.manager.ResponseEvents;
import org.asteriskjava.manager.TimeoutException;
import org.asteriskjava.manager.action.EventGeneratingAction;
import org.asteriskjava.manager.action.EventsAction;
import org.asteriskjava.manager.action.ManagerAction;
import org.asteriskjava.manager.action.PingAction;
import org.asteriskjava.manager.event.ManagerEvent;
import org.asteriskjava.manager.response.ManagerResponse;

import com.bytedesk.call.pbx.asterisk.AsteriskConnectionStateListener.State;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
/**
 * Owns the single AMI connection to Asterisk: login, event subscription, keep-alive,
 * reconnect with exponential back-off, and a synchronous {@link #send(ManagerAction, long)}
 * for adapters. Failures are surfaced as exceptions; nothing here pretends a command
 * succeeded when the connection is down, and actions are never retried automatically
 * because Originate/Redirect/Hangup are side-effecting.
 */
@Slf4j
public class AmiClient implements ManagerEventListener {

    private final CallAsteriskProperties properties;
    private final List<AsteriskEventListener> listeners = new CopyOnWriteArrayList<>();
    private final List<AsteriskConnectionStateListener> stateListeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicBoolean authenticated = new AtomicBoolean(false);
    private final AtomicInteger reconnectAttempt = new AtomicInteger();
    private final Object connectionLock = new Object();

    private volatile ManagerConnection connection;
    private ScheduledExecutorService keepAliveExecutor;

    public AmiClient(CallAsteriskProperties properties) {
        this.properties = properties;
    }

    public void addEventListener(AsteriskEventListener listener) {
        listeners.add(listener);
    }

    public void addStateListener(AsteriskConnectionStateListener listener) {
        stateListeners.add(listener);
    }

    @PostConstruct
    public void start() {
        if (!properties.isEnabled()) {
            log.info("AMI client disabled (bytedesk.call.asterisk.enabled=false)");
            return;
        }
        if (!started.compareAndSet(false, true)) {
            return;
        }
        if (!properties.hasCredentials()) {
            log.error("AMI credentials missing: set bytedesk.call.asterisk.ami.username and "
                    + "ASTERISK_AMI_PASSWORD; the asterisk provider will stay DOWN");
            return;
        }
        try {
            connect();
        } catch (Exception ex) {
            // Startup does not fail; health indicator reports DOWN and reconnect continues in background.
            log.warn("AMI initial connect failed (will retry in background): {}", ex.getMessage());
            scheduleReconnect();
        }
        startKeepAlive();
    }

    @PreDestroy
    public void stop() {
        if (!started.compareAndSet(true, false)) {
            return;
        }
        if (keepAliveExecutor != null) {
            keepAliveExecutor.shutdownNow();
            keepAliveExecutor = null;
        }
        synchronized (connectionLock) {
            try {
                if (connection != null) {
                    connection.logoff();
                }
            } catch (RuntimeException ex) {
                log.debug("AMI logoff ignored: {}", ex.getMessage());
            }
            connection = null;
        }
        authenticated.set(false);
        notifyState(State.STOPPED, "stopped");
    }

    /** True only while logged in and the socket is usable. */
    public boolean isAuthenticated() {
        return authenticated.get();
    }

    public String host() {
        return properties.getAmi().getHost() + ":" + properties.getAmi().getPort();
    }

    /**
     * Send an action synchronously. Never retries: a timeout is an <em>unknown outcome</em>,
     * which callers must reconcile rather than re-issue.
     */
    public ManagerResponse send(ManagerAction action, long timeoutMs)
            throws IOException, TimeoutException, AuthenticationFailedException, IllegalStateException {
        ManagerConnection current = connection;
        if (current == null || !authenticated.get()) {
            throw new IllegalStateException("AMI not connected");
        }
        return current.sendAction(action, timeoutMs);
    }

    public ManagerResponse send(ManagerAction action)
            throws IOException, TimeoutException, AuthenticationFailedException, IllegalStateException {
        return send(action, Math.max(1000L, properties.getAmi().getConnectTimeoutSeconds() * 1000L));
    }

    /** Event-generating action (Status, PJSipShowEndpoints, ...); waits for the completion event. */
    public ResponseEvents sendEventGenerating(EventGeneratingAction action, long timeoutMs)
            throws EventTimeoutException, IOException, IllegalStateException {
        ManagerConnection current = connection;
        if (current == null || !authenticated.get()) {
            throw new IllegalStateException("AMI not connected");
        }
        return current.sendEventGeneratingAction(action, timeoutMs);
    }

    @Override
    public void onManagerEvent(ManagerEvent event) {
        if (event == null) {
            return;
        }
        for (AsteriskEventListener listener : listeners) {
            try {
                listener.onAsteriskEvent(event);
            } catch (RuntimeException ex) {
                log.warn("AMI event listener failed on {}: {}", event.getClass().getSimpleName(), ex.getMessage());
            }
        }
    }

    private void connect() throws IOException, AuthenticationFailedException, TimeoutException, IllegalStateException {
        synchronized (connectionLock) {
            CallAsteriskProperties.Ami ami = properties.getAmi();
            DefaultManagerConnection c = new DefaultManagerConnection(ami.getHost(), ami.getPort(),
                    ami.getUsername(), properties.resolvedPassword());
            c.setDefaultResponseTimeout(ami.getConnectTimeoutSeconds() * 1000L);
            c.setDefaultEventTimeout(ami.getConnectTimeoutSeconds() * 1000L);
            c.addEventListener(this);
            c.login();
            connection = c;
            authenticated.set(true);
            reconnectAttempt.set(0);
            List<String> events = ami.getEvents();
            String classes = events == null || events.isEmpty() ? "call" : String.join(",", events);
            try {
                ManagerResponse r = c.sendAction(new EventsAction(classes), 5000L);
                log.info("AMI connected to {} and subscribed events={} -> {}", host(), classes, r.getResponse());
            } catch (Exception ex) {
                log.warn("AMI connected but event subscription failed: {}", ex.getMessage());
            }
            notifyState(State.CONNECTED, "connected to " + host());
        }
    }

    void scheduleReconnect() {
        if (!started.get()) {
            return;
        }
        int attempt = reconnectAttempt.getAndIncrement();
        long delay = Math.min(properties.getAmi().getMaxReconnectDelayMs(),
                (long) properties.getAmi().getReconnectDelayMs() * (1L << Math.min(attempt, 6)));
        log.info("AMI reconnect #{} scheduled in {} ms", attempt + 1, delay);
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return;
            }
            if (!started.get()) {
                return;
            }
            try {
                connect();
            } catch (Exception ex) {
                log.warn("AMI reconnect #{} failed: {}", attempt + 1, ex.getMessage());
                scheduleReconnect();
            }
        }, "ami-reconnect-" + attempt);
        t.setDaemon(true);
        t.start();
    }

    private void startKeepAlive() {
        int seconds = properties.getAmi().getKeepAliveSeconds();
        if (seconds <= 0) {
            return;
        }
        keepAliveExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ami-keepalive");
            t.setDaemon(true);
            return t;
        });
        keepAliveExecutor.scheduleWithFixedDelay(() -> {
            if (!started.get()) {
                return;
            }
            try {
                ManagerResponse r = send(new PingAction(), 5000L);
                if (r == null || !"Success".equalsIgnoreCase(r.getResponse())) {
                    throw new IOException("AMI ping rejected: " + (r == null ? null : r.getMessage()));
                }
            } catch (Exception ex) {
                if (!authenticated.getAndSet(false)) {
                    return;
                }
                log.warn("AMI keep-alive failed, marking disconnected: {}", ex.getMessage());
                notifyState(State.DISCONNECTED, ex.getMessage());
                synchronized (connectionLock) {
                    try {
                        if (connection != null) {
                            connection.logoff();
                        }
                    } catch (RuntimeException ignore) {
                        // best effort
                    }
                    connection = null;
                }
                scheduleReconnect();
            }
        }, seconds, seconds, TimeUnit.SECONDS);
    }

    private void notifyState(State state, String detail) {
        for (AsteriskConnectionStateListener l : stateListeners) {
            try {
                l.onStateChange(state, detail);
            } catch (RuntimeException ex) {
                log.debug("AMI state listener failed: {}", ex.getMessage());
            }
        }
    }

    /** Receives every AMI event; implementers translate and must not throw. */
    public interface AsteriskEventListener {
        void onAsteriskEvent(ManagerEvent event);
    }
}
