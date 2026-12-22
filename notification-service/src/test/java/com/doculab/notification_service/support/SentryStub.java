package com.doculab.notification_service.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPInputStream;

/** Minimal Sentry/GlitchTip ingest endpoint on 127.0.0.1 that records each envelope. */
public final class SentryStub implements AutoCloseable {

    private final HttpServer server;
    private final List<String> envelopes = new CopyOnWriteArrayList<>();

    private SentryStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/", exchange -> {
            InputStream in = exchange.getRequestBody();
            if ("gzip".equalsIgnoreCase(exchange.getRequestHeaders().getFirst("Content-Encoding"))) {
                in = new GZIPInputStream(in);
            }
            envelopes.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            byte[] ok = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            exchange.getResponseBody().write(ok);
            exchange.close();
        });
        server.start();
    }

    public static SentryStub start() {
        try {
            return new SentryStub();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A DSN pointing at this stub (project 1, dummy public key). */
    public String dsn() {
        return "http://stubpublickey@127.0.0.1:" + server.getAddress().getPort() + "/1";
    }

    public List<String> envelopes() {
        return envelopes;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
