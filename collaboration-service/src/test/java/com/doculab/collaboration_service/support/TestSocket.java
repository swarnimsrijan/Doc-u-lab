package com.doculab.collaboration_service.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A WebSocket client for tests that queues every message it receives. */
public final class TestSocket implements AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final BlockingQueue<JsonNode> inbox = new LinkedBlockingQueue<>();
    private final List<String> raw = new ArrayList<>();
    private final CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
    private final WebSocketSession session;

    private TestSocket(URI uri, String origin) throws Exception {
        var headers = new WebSocketHttpHeaders();
        if (origin != null) {
            headers.setOrigin(origin);
        }
        session = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession s, TextMessage message) throws Exception {
                synchronized (raw) {
                    raw.add(message.getPayload());
                }
                inbox.add(JSON.readTree(message.getPayload()));
            }

            @Override
            public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
                closed.complete(status);
            }
        }, headers, uri).get(5, TimeUnit.SECONDS);
    }

    public static TestSocket open(int port, String path, String origin) throws Exception {
        return new TestSocket(URI.create("ws://127.0.0.1:" + port + path), origin);
    }

    public void send(Map<String, ?> message) throws Exception {
        session.sendMessage(new TextMessage(JSON.writeValueAsString(message)));
    }

    /** The next message of {@code type}, skipping others; fails after 5 s. */
    public JsonNode next(String type) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            JsonNode m = inbox.poll(100, TimeUnit.MILLISECONDS);
            if (m != null && type.equals(m.path("type").asText())) {
                return m;
            }
        }
        throw new AssertionError("no '" + type + "' message within 5 s");
    }

    /** Waits briefly and returns whether a message of {@code type} arrived. */
    public boolean receives(String type, long millis) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (System.nanoTime() < deadline) {
            JsonNode m = inbox.poll(50, TimeUnit.MILLISECONDS);
            if (m != null && type.equals(m.path("type").asText())) {
                return true;
            }
        }
        return false;
    }

    public CloseStatus awaitClose() throws Exception {
        return closed.get(5, TimeUnit.SECONDS);
    }

    public List<String> rawMessages() {
        synchronized (raw) {
            return List.copyOf(raw);
        }
    }

    @Override
    public void close() throws Exception {
        if (session.isOpen()) {
            session.close();
        }
    }
}
