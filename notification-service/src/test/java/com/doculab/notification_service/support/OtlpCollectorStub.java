package com.doculab.notification_service.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Minimal OTLP/HTTP metrics receiver on 127.0.0.1 that records each export request. */
public final class OtlpCollectorStub implements AutoCloseable {

    public record Export(String contentType, String body) {
    }

    private final HttpServer server;
    private final List<Export> exports = new CopyOnWriteArrayList<>();

    private OtlpCollectorStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/metrics", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            // Protobuf keeps strings as raw UTF-8, so attribute and metric names can be searched for.
            exports.add(new Export(exchange.getRequestHeaders().getFirst("Content-Type"),
                    new String(body, StandardCharsets.ISO_8859_1)));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
    }

    public static OtlpCollectorStub start() {
        try {
            return new OtlpCollectorStub();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/metrics";
    }

    public List<Export> exports() {
        return exports;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
