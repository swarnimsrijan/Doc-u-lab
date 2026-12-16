package com.doculab.collaboration_service.config;

import com.doculab.collaboration_service.ws.CollabWebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    /** Idle sockets are closed; clients ping every 30 s. */
    private static final long IDLE_TIMEOUT_MS = 90_000;

    private final CollabWebSocketHandler handler;
    private final CollabProperties properties;

    public WebSocketConfig(CollabWebSocketHandler handler, CollabProperties properties) {
        this.handler = handler;
        this.properties = properties;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Exact origins only: a page on another site can't open a socket with a user's token.
        registry.addHandler(handler, "/ws/documents/*")
                .setAllowedOrigins(properties.cors().allowedOrigins().toArray(String[]::new));
    }

    @Bean
    public ServletServerContainerFactoryBean webSocketContainer() {
        // A save carries the text and a base64 snapshot, each up to maxUpdateBytes.
        int maxMessage = properties.collab().maxUpdateBytes() * 3 + 64 * 1024;
        var container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(maxMessage);
        container.setMaxBinaryMessageBufferSize(1024);
        container.setMaxSessionIdleTimeout(IDLE_TIMEOUT_MS);
        return container;
    }
}
