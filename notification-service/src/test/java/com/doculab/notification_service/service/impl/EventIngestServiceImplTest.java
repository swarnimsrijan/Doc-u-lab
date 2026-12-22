package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.dao.ProcessedEventDao;
import com.doculab.notification_service.service.handler.EventHandler;
import com.doculab.events.EventEnvelope;
import com.doculab.events.MalformedEventException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.doculab.notification_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class EventIngestServiceImplTest {

    final ProcessedEventDao processed = mock(ProcessedEventDao.class);
    final EventHandler handler = mock(EventHandler.class);
    final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
    EventIngestServiceImpl service;

    EventIngestServiceImpl service() {
        when(handler.topics()).thenReturn(Set.of("thing.happened"));
        return new EventIngestServiceImpl(List.of(handler), processed, json, Clock.systemUTC());
    }

    @Test
    void handlesAnEventOnceAndSkipsRedeliveries() {
        service = service();
        UUID id = UUID.randomUUID();
        when(processed.markProcessed(eq(id), eq("thing.happened"), any())).thenReturn(true, false);
        String message = event(id, "thing.happened", null, Map.of("x", 1));

        service.ingest("thing.happened", message);
        service.ingest("thing.happened", message);

        verify(handler, times(1)).handle(any(EventEnvelope.class));
    }

    @Test
    void unprocessableMessagesAreMalformedAndNeverHandled() {
        service = service();
        String secret = "secret-comment-text";
        for (String message : new String[] {
                null, "", "not json " + secret, "{\"type\":\"thing.happened\",\"data\":{\"t\":\"" + secret + "\"}}",
                event("other.topic", null, Map.of("t", secret)),
                event("thing.happened", null, Map.of("t", secret)).replace("\"version\":1", "\"version\":2")}) {
            assertThatThrownBy(() -> service.ingest("thing.happened", message))
                    .isInstanceOf(MalformedEventException.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(secret));
        }
        assertThatThrownBy(() -> service.ingest("unknown.topic", event("unknown.topic", null, Map.of())))
                .isInstanceOf(MalformedEventException.class);
        verify(handler, never()).handle(any());
        verify(processed, never()).markProcessed(any(), anyString(), any());
    }

    @Test
    void twoHandlersForOneTopicIsAStartupError() {
        EventHandler other = mock(EventHandler.class);
        when(handler.topics()).thenReturn(Set.of("thing.happened"));
        when(other.topics()).thenReturn(Set.of("thing.happened"));
        assertThatThrownBy(() -> new EventIngestServiceImpl(List.of(handler, other), processed, json, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }
}
