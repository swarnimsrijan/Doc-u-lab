package com.doculab.collaboration_service.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fake document-service on 127.0.0.1: GET a document and PUT its content, with access decided per
 * bearer token. Canned failures can be queued per document.
 */
public final class StubDocumentService implements AutoCloseable {

    public record Save(UUID documentId, String token, String content, long baseRevision) {
    }

    private static final Pattern GET = Pattern.compile("^/api/v1/documents/([0-9a-f-]{36})$");
    private static final Pattern PUT = Pattern.compile("^/api/v1/documents/([0-9a-f-]{36})/content$");

    private final ObjectMapper json = new ObjectMapper();
    private final HttpServer server;
    private final Map<UUID, String> content = new ConcurrentHashMap<>();
    private final Map<UUID, Long> revision = new ConcurrentHashMap<>();
    private final Map<String, String> access = new ConcurrentHashMap<>(); // documentId|token -> level
    private final Map<UUID, Queue<int[]>> failures = new ConcurrentHashMap<>(); // {status, currentRevision}
    private final List<Save> saves = new CopyOnWriteArrayList<>();
    private volatile boolean down;

    public StubDocumentService() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public UUID newDocument(String initialContent) {
        UUID id = UUID.randomUUID();
        content.put(id, initialContent);
        revision.put(id, 0L);
        return id;
    }

    public void grant(UUID documentId, String token, String level) {
        access.put(documentId + "|" + token, level);
    }

    public void revoke(UUID documentId, String token) {
        access.remove(documentId + "|" + token);
    }

    /** The next PUT for this document fails with {@code status} (409 carries {@code currentRevision}). */
    public void failNextSave(UUID documentId, int status, long currentRevision) {
        failures.computeIfAbsent(documentId, k -> new ConcurrentLinkedQueue<>()).add(new int[] {status, (int) currentRevision});
    }

    /** Someone edits the document outside a co-editing session (REST save or version restore). */
    public void editOutside(UUID documentId, String newContent) {
        content.put(documentId, newContent);
        revision.merge(documentId, 1L, Long::sum);
    }

    public void down(boolean down) {
        this.down = down;
    }

    public List<Save> saves() {
        return saves;
    }

    public String content(UUID documentId) {
        return content.get(documentId);
    }

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            if (down) {
                respond(ex, 503, Map.of("errorCode", "UNAVAILABLE"));
                return;
            }
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            String token = auth != null && auth.startsWith("Bearer ") ? auth.substring(7) : "";
            String path = ex.getRequestURI().getPath();
            Matcher get = GET.matcher(path);
            Matcher put = PUT.matcher(path);
            if ("GET".equals(ex.getRequestMethod()) && get.matches()) {
                UUID id = UUID.fromString(get.group(1));
                String level = access.get(id + "|" + token);
                if (level == null || !content.containsKey(id)) {
                    respond(ex, 404, Map.of("errorCode", "DOCUMENT_NOT_FOUND"));
                    return;
                }
                respond(ex, 200, Map.of("data", Map.of("documentId", id.toString(), "content", content.get(id),
                        "revision", revision.get(id), "myAccess", level)));
            } else if ("PUT".equals(ex.getRequestMethod()) && put.matches()) {
                UUID id = UUID.fromString(put.group(1));
                JsonNode body = json.readTree(ex.getRequestBody().readAllBytes());
                saves.add(new Save(id, token, body.path("content").asText(), body.path("baseRevision").asLong()));
                String level = access.get(id + "|" + token);
                if (level == null) {
                    respond(ex, 404, Map.of("errorCode", "DOCUMENT_NOT_FOUND"));
                    return;
                }
                if ("READER".equals(level)) {
                    respond(ex, 403, Map.of("errorCode", "INSUFFICIENT_ROLE"));
                    return;
                }
                int[] failure = failures.getOrDefault(id, new ConcurrentLinkedQueue<>()).poll();
                if (failure != null) {
                    if (failure[0] == 409) {
                        revision.put(id, (long) failure[1]);
                        respond(ex, 409, Map.of("errorCode", "EDIT_CONFLICT", "errorMessage", "changed",
                                "details", Map.of("currentRevision", failure[1])));
                    } else {
                        respond(ex, failure[0], Map.of("errorCode", "INVALID_CONTENT", "errorMessage", "not valid JSON"));
                    }
                    return;
                }
                long current = revision.get(id);
                if (body.path("baseRevision").asLong() != current) {
                    respond(ex, 409, Map.of("errorCode", "EDIT_CONFLICT", "details", Map.of("currentRevision", current)));
                    return;
                }
                content.put(id, body.path("content").asText());
                revision.put(id, current + 1);
                respond(ex, 200, Map.of("data", Map.of("documentId", id.toString(), "content", content.get(id),
                        "revision", current + 1, "myAccess", level)));
            } else {
                respond(ex, 404, Map.of("errorCode", "NOT_FOUND"));
            }
        }
    }

    private void respond(HttpExchange ex, int status, Object body) throws IOException {
        byte[] bytes = json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
