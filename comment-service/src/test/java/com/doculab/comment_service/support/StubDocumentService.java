package com.doculab.comment_service.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A tiny HTTP stand-in for document-service's {@code GET /api/v1/documents/{id}}: answers with the
 * access level registered for (document, bearer token), or 404.
 */
public final class StubDocumentService implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, String> access = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> owners = new ConcurrentHashMap<>();
    private final AtomicReference<Integer> forcedStatus = new AtomicReference<>();
    private final AtomicReference<String> lastAuthorization = new AtomicReference<>();

    public StubDocumentService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/documents/", exchange -> {
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            lastAuthorization.set(authorization);
            String id = exchange.getRequestURI().getPath().substring("/api/v1/documents/".length());
            Integer forced = forcedStatus.get();
            String level = access.get(id + "|" + authorization);
            int status = forced != null ? forced : level == null ? 404 : 200;
            byte[] body = status == 200
                    ? ("{\"success\":true,\"data\":{\"documentId\":\"" + id + "\",\"myAccess\":\"" + level
                    + "\",\"ownerId\":\"" + owners.get(UUID.fromString(id)) + "\"}}").getBytes(StandardCharsets.UTF_8)
                    : "{\"errorCode\":\"X\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void grant(UUID documentId, UUID ownerId, String bearer, String level) {
        owners.put(documentId, ownerId);
        access.put(documentId + "|" + bearer, level);
    }

    public void forceStatus(Integer status) {
        forcedStatus.set(status);
    }

    public String lastAuthorization() {
        return lastAuthorization.get();
    }

    public void reset() {
        access.clear();
        owners.clear();
        forcedStatus.set(null);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
