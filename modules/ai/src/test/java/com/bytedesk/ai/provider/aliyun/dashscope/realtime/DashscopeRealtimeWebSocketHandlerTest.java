/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.realtime;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeConnectionLedger;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeControlEventGuard;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeHandshakeInterceptor;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore.Ticket;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport;

/**
 * P3 WS 桥接 Handler：门禁、控制事件拒绝、以及针对本地模拟上游的双向文本 / 二进制转发。
 *
 * <p>模拟上游用 JDK {@code HttpServer} 实现最小 WebSocket 服务端（RFC 6455 握手 + 帧解析），
 * 不出网。</p>
 */
class DashscopeRealtimeWebSocketHandlerTest {

    private AliyunRealtimeProperties properties;

    private AliyunRealtimeUrlSupport urlSupport;

    private AliyunRealtimeConnectionLedger ledger;

    private AliyunRestClientSupport support;

    private DashscopeRealtimeWebSocketHandler handler;

    private MockWebSocketUpstream upstream;

    @BeforeEach
    void setUp() throws Exception {
        upstream = new MockWebSocketUpstream();
        upstream.start();
        // provider baseUrl points at the mock upstream host via explicit ws-url
        support = support(providers(), authServiceFor(user("org-a", false), false),
                "http://127.0.0.1:" + upstream.port() + "/api/v1", "");
        properties = new AliyunRealtimeProperties();
        properties.setEnabled(true);
        properties.setAllowedOrigins(List.of("https://admin.example.com"));
        properties.setAllowedModels(List.of("qwen-audio-3.1-tts-flash", "qwen3.8-omni-flash-realtime"));
        properties.setMaxMessageBytes(1024);
        properties.setWsUrl("ws://127.0.0.1:" + upstream.port() + "/api-ws/v1/inference");
        urlSupport = new AliyunRealtimeUrlSupport(properties);
        ledger = new AliyunRealtimeConnectionLedger(properties);
        handler = new DashscopeRealtimeWebSocketHandler(properties, urlSupport, new AliyunRealtimeControlEventGuard(urlSupport),
                ledger, support);
    }

    @AfterEach
    void tearDown() throws Exception {
        handler.shutdown();
        upstream.stop();
    }

    // ────────────────────────────── gating ──────────────────────────────

    @Test
    void rejectsConnectionWithoutHandshakeAttributes() throws Exception {
        WebSocketSession session = sessionWithAttributes(new HashMap<>());

        handler.afterConnectionEstablished(session);

        verify(session).close(any(CloseStatus.class));
        assertEquals(0, ledger.size());
    }

    @Test
    void rejectsConnectionWhenPerUserLimitReached() throws Exception {
        properties.setMaxConcurrentPerUser(1);
        ledger.tryAcquire("other", "u1", "org-a", "m");
        WebSocketSession session = inferenceSession("qwen-audio-3.1-tts-flash", "u1");

        handler.afterConnectionEstablished(session);

        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void rejectsConnectionWhenProviderIsNotConfigured() throws Exception {
        // providerUid points at a provider that does not exist → fail closed
        WebSocketSession session = inferenceSession("qwen-audio-3.1-tts-flash", "u1");
        session.getAttributes().put(AliyunRealtimeHandshakeInterceptor.TICKET_ATTRIBUTE,
                new Ticket("u1", "org-a", "missing-provider", "qwen-audio-3.1-tts-flash", java.time.Instant.now().plusSeconds(60)));

        handler.afterConnectionEstablished(session);

        verify(session).close(any(CloseStatus.class));
        assertEquals(0, ledger.size(), "a failed connection must release its ledger slot");
    }

    // ────────────────────────────── control events ──────────────────────────────

    @Test
    void rejectsRunTaskWithDisallowedModelAndClosesConnection() throws Exception {
        WebSocketSession session = connectedInferenceSession("qwen-audio-3.1-tts-flash");

        handler.handleTextMessage(session, new TextMessage(
                "{\"header\":{\"action\":\"run-task\"},\"payload\":{\"model\":\"expensive-model\"}}"));

        verify(session, atLeastOnce()).sendMessage(any(WebSocketMessage.class));
        verify(session).close(any(CloseStatus.class));
        assertEquals(0, ledger.size(), "rejected control event must release the connection");
        assertTrue(upstream.receivedTexts().isEmpty(), "rejected frame must never reach the upstream");
    }

    @Test
    void rejectsOversizedFrameBeforeForwarding() throws Exception {
        WebSocketSession session = connectedInferenceSession("qwen-audio-3.1-tts-flash");
        char[] big = new char[2048];
        java.util.Arrays.fill(big, 'a');

        handler.handleTextMessage(session, new TextMessage(new String(big)));

        verify(session).close(any(CloseStatus.class));
        assertEquals(0, ledger.size());
        assertTrue(upstream.receivedTexts().isEmpty());
    }

    // ────────────────────────────── end-to-end relay ──────────────────────────────

    @Test
    void relaysAllowedTextAndBinaryFramesBothDirections() throws Exception {
        WebSocketSession session = connectedInferenceSession("qwen-audio-3.1-tts-flash");
        String runTask = "{\"header\":{\"action\":\"run-task\",\"task_id\":\"t1\"},\"payload\":{\"model\":\"qwen-audio-3.1-tts-flash\"}}";

        handler.handleTextMessage(session, new TextMessage(runTask));
        String upstreamText = upstream.receivedTexts().poll(5, TimeUnit.SECONDS);
        assertNotNull(upstreamText, "allowed control event must reach the upstream");
        assertEquals(runTask, upstreamText);

        byte[] audio = { 1, 2, 3, 4 };
        handler.handleBinaryMessage(session, new BinaryMessage(audio));
        byte[] upstreamBinary = upstream.receivedBinaries().poll(5, TimeUnit.SECONDS);
        assertNotNull(upstreamBinary, "binary frame must reach the upstream");
        assertEquals(ByteBuffer.wrap(audio), ByteBuffer.wrap(upstreamBinary));

        // upstream → browser: text and binary
        upstream.sendText("{\"header\":{\"event\":\"task-started\"}}");
        TextMessage relayedText = pollSentText(session);
        assertNotNull(relayedText);
        assertEquals("{\"header\":{\"event\":\"task-started\"}}", relayedText.getPayload());

        byte[] pcm = { 9, 8, 7 };
        upstream.sendBinary(pcm);
        BinaryMessage relayedBinary = pollSentBinary(session);
        assertNotNull(relayedBinary, "binary audio from upstream must be relayed");
        assertEquals(ByteBuffer.wrap(pcm), relayedBinary.getPayload());

        assertEquals(1, ledger.size(), "a live bridge occupies exactly one ledger slot");
        assertTrue(upstream.lastAuthorization().startsWith("Bearer "), "upstream handshake must carry the Bearer key");
    }

    @Test
    void closingTheBrowserSessionClosesTheUpstreamAndReleasesTheLedger() throws Exception {
        WebSocketSession session = connectedInferenceSession("qwen-audio-3.1-tts-flash");
        assertEquals(1, ledger.size());

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        assertEquals(0, ledger.size());
        assertTrue(upstream.awaitClosed(5, TimeUnit.SECONDS), "upstream must be closed when the browser disconnects");
    }

    // ────────────────────────────── fixtures ──────────────────────────────

    private WebSocketSession connectedInferenceSession(String model) throws Exception {
        WebSocketSession session = inferenceSession(model, "u1");
        handler.afterConnectionEstablished(session);
        assertNotNull(upstream.awaitHandshake(5, TimeUnit.SECONDS), "bridge must connect to the upstream");
        return session;
    }

    private static WebSocketSession inferenceSession(String model, String userUid) {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(AliyunRealtimeHandshakeInterceptor.TICKET_ATTRIBUTE,
                new Ticket(userUid, "org-a", null, model, java.time.Instant.now().plusSeconds(60)));
        attributes.put(AliyunRealtimeHandshakeInterceptor.MODEL_ATTRIBUTE, model);
        attributes.put(AliyunRealtimeHandshakeInterceptor.KIND_ATTRIBUTE, "inference");
        return sessionWithAttributes(attributes);
    }

    /** A mock browser session whose outbound messages land in inspectable queues. */
    private static WebSocketSession sessionWithAttributes(Map<String, Object> attributes) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s-" + System.nanoTime());
        when(session.isOpen()).thenReturn(true);
        when(session.getAttributes()).thenReturn(attributes);
        BlockingQueue<WebSocketMessage<?>> sent = new LinkedBlockingQueue<>();
        try {
            org.mockito.Mockito.doAnswer(invocation -> {
                sent.add(invocation.getArgument(0));
                return null;
            }).when(session).sendMessage(any(WebSocketMessage.class));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        SENT.computeIfAbsent(session, k -> sent);
        return session;
    }

    private static final Map<WebSocketSession, BlockingQueue<WebSocketMessage<?>>> SENT = new java.util.concurrent.ConcurrentHashMap<>();

    private static TextMessage pollSentText(WebSocketSession session) throws InterruptedException {
        while (true) {
            WebSocketMessage<?> message = SENT.get(session).poll(5, TimeUnit.SECONDS);
            if (message == null) {
                return null;
            }
            if (message instanceof TextMessage text) {
                return text;
            }
        }
    }

    private static BinaryMessage pollSentBinary(WebSocketSession session) throws InterruptedException {
        while (true) {
            WebSocketMessage<?> message = SENT.get(session).poll(5, TimeUnit.SECONDS);
            if (message == null) {
                return null;
            }
            if (message instanceof BinaryMessage binary) {
                return binary;
            }
        }
    }

    /**
     * Minimal RFC 6455 server on a raw {@link ServerSocket}: completes the upgrade handshake, decodes masked
     * client frames (text / binary) and can push unmasked server frames. JDK {@code HttpServer} cannot be used
     * because it closes the stream right after a 101 response.
     */
    static final class MockWebSocketUpstream {

        private ServerSocket serverSocket;

        private volatile Socket client;

        private volatile java.io.InputStream in;

        private volatile java.io.OutputStream out;

        private final BlockingQueue<String> texts = new LinkedBlockingQueue<>();

        private final BlockingQueue<byte[]> binaries = new LinkedBlockingQueue<>();

        private final BlockingQueue<Boolean> handshakes = new LinkedBlockingQueue<>();

        private volatile String authorization;

        private volatile boolean closed;

        int port() {
            return serverSocket.getLocalPort();
        }

        void start() throws IOException {
            serverSocket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            Thread acceptor = new Thread(() -> {
                try {
                    Socket socket = serverSocket.accept();
                    client = socket;
                    in = new java.io.BufferedInputStream(socket.getInputStream());
                    out = new java.io.BufferedOutputStream(socket.getOutputStream());
                    handshake();
                    readFrames();
                } catch (Exception e) {
                    // client disconnected or handshake failed
                } finally {
                    closed = true;
                }
            }, "mock-ws-upstream");
            acceptor.setDaemon(true);
            acceptor.start();
        }

        void stop() {
            try {
                serverSocket.close();
            } catch (IOException e) {
                // ignore
            }
            closeClient();
        }

        private void closeClient() {
            Socket socket = client;
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException e) {
                    // ignore
                }
            }
        }

        BlockingQueue<String> receivedTexts() {
            return texts;
        }

        BlockingQueue<byte[]> receivedBinaries() {
            return binaries;
        }

        Boolean awaitHandshake(long timeout, TimeUnit unit) throws InterruptedException {
            return handshakes.poll(timeout, unit);
        }

        String lastAuthorization() {
            return authorization;
        }

        boolean awaitClosed(long timeout, TimeUnit unit) throws InterruptedException {
            long deadline = System.nanoTime() + unit.toNanos(timeout);
            while (System.nanoTime() < deadline) {
                if (closed) {
                    return true;
                }
                Thread.sleep(20);
            }
            return false;
        }

        void sendText(String payload) throws IOException {
            writeFrame(0x1, payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        void sendBinary(byte[] payload) throws IOException {
            writeFrame(0x2, payload);
        }

        private void handshake() throws Exception {
            String requestLine = readLine();
            Map<String, String> headers = new java.util.HashMap<>();
            String line;
            while (!(line = readLine()).isEmpty()) {
                int idx = line.indexOf(':');
                if (idx > 0) {
                    headers.put(line.substring(0, idx).trim().toLowerCase(), line.substring(idx + 1).trim());
                }
            }
            authorization = headers.get("authorization");
            String key = headers.get("sec-websocket-key");
            if (key == null) {
                throw new IOException("not a websocket upgrade: " + requestLine);
            }
            String accept = websocketAccept(key);
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            out.flush();
            handshakes.add(true);
        }

        private String readLine() throws IOException {
            StringBuilder builder = new StringBuilder();
            int previous = -1;
            int c;
            while ((c = in.read()) >= 0) {
                if (previous == '\r' && c == '\n') {
                    builder.setLength(builder.length() - 1);
                    return builder.toString();
                }
                builder.append((char) c);
                previous = c;
            }
            throw new EOFException("connection closed during handshake");
        }

        private static String websocketAccept(String key) throws IOException {
            try {
                byte[] digest = java.security.MessageDigest.getInstance("SHA-1")
                        .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                return java.util.Base64.getEncoder().encodeToString(digest);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IOException("SHA-1 unavailable", e);
            }
        }

        private void readFrames() throws IOException {
            while (true) {
                int b1 = in.read();
                int b2 = in.read();
                if (b1 < 0 || b2 < 0) {
                    return;
                }
                boolean fin = (b1 & 0x80) != 0;
                int opcode = b1 & 0x0F;
                boolean masked = (b2 & 0x80) != 0;
                long length = b2 & 0x7F;
                if (length == 126) {
                    length = (in.read() << 8) | in.read();
                } else if (length == 127) {
                    length = 0;
                    for (int i = 0; i < 8; i++) {
                        length = (length << 8) | in.read();
                    }
                }
                byte[] mask = new byte[4];
                if (masked) {
                    in.read(mask);
                }
                byte[] payload = new byte[(int) length];
                int read = 0;
                while (read < payload.length) {
                    int n = in.read(payload, read, payload.length - read);
                    if (n < 0) {
                        return;
                    }
                    read += n;
                }
                if (masked) {
                    for (int i = 0; i < payload.length; i++) {
                        payload[i] ^= mask[i & 3];
                    }
                }
                if (opcode == 0x8) {
                    return;
                }
                if (opcode == 0x1) {
                    texts.add(new String(payload, java.nio.charset.StandardCharsets.UTF_8));
                } else if (opcode == 0x2) {
                    binaries.add(payload);
                }
                if (!fin) {
                    continue;
                }
            }
        }

        private synchronized void writeFrame(int opcode, byte[] payload) throws IOException {
            java.io.OutputStream stream = out;
            if (stream == null) {
                throw new IOException("not connected");
            }
            stream.write(0x80 | opcode);
            if (payload.length < 126) {
                stream.write(payload.length);
            } else if (payload.length < 65536) {
                stream.write(126);
                stream.write(payload.length >>> 8);
                stream.write(payload.length);
            } else {
                stream.write(127);
                for (int i = 7; i >= 0; i--) {
                    stream.write(payload.length >>> (8 * i));
                }
            }
            stream.write(payload);
            stream.flush();
        }
    }
}
