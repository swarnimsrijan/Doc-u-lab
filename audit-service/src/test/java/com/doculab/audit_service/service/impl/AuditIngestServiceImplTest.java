package com.doculab.audit_service.service.impl;

import com.doculab.audit_service.config.AuditProperties;
import com.doculab.audit_service.dao.AuditEventDao;
import com.doculab.audit_service.model.AuditEvent;
import com.doculab.audit_service.service.redaction.FieldListRedactor;
import com.doculab.events.MalformedEventException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.doculab.audit_service.support.TestEvents.data;
import static com.doculab.audit_service.support.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditIngestServiceImplTest {

    final Instant now = Instant.parse("2026-12-25T10:00:00Z");
    final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
    final AuditEventDao dao = mock(AuditEventDao.class);
    final AuditProperties properties = new AuditProperties(false, 0, Duration.ofSeconds(1), Duration.ofSeconds(1),
            Set.of("email", "excerpt"));
    final AuditIngestServiceImpl service = new AuditIngestServiceImpl(dao, new FieldListRedactor(properties, json), json,
            Clock.fixed(now, ZoneOffset.UTC));
    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID doc = UUID.randomUUID();

    AuditEvent stored() {
        ArgumentCaptor<AuditEvent> row = ArgumentCaptor.forClass(AuditEvent.class);
        verify(dao).append(row.capture());
        return row.getValue();
    }

    @Test
    void storesTheEnvelopeAndPullsOutTheDocumentAndUser() {
        when(dao.append(any())).thenReturn(true);
        UUID id = UUID.randomUUID();

        service.ingest("document.shared", event(id, "document.shared", alice,
                data("documentId", doc, "userId", bob, "access", "EDITOR", "title", "Plan")));

        AuditEvent row = stored();
        assertThat(row.getEventId()).isEqualTo(id);
        assertThat(row.getType()).isEqualTo("document.shared");
        assertThat(row.getActorId()).isEqualTo(alice);
        assertThat(row.getDocumentId()).isEqualTo(doc);
        assertThat(row.getUserId()).isEqualTo(bob);
        assertThat(row.getRecordedAt()).isEqualTo(now);
        assertThat(row.getData()).containsEntry("access", "EDITOR").containsEntry("title", "Plan");
    }

    @Test
    void dropsEmailAndCommentExcerpt() {
        service.ingest("user.registered", event("user.registered", alice,
                data("userId", alice, "username", "alice", "email", "alice@example.com")));
        assertThat(stored().getData()).containsOnlyKeys("userId", "username");

        reset(dao);
        service.ingest("comment.created", event("comment.created", bob,
                data("documentId", doc, "commentId", UUID.randomUUID(), "excerpt", "secret words", "mentions", new String[] {"alice"})));
        assertThat(stored().getData()).doesNotContainKey("excerpt").containsKeys("commentId", "mentions");
    }

    @Test
    void keepsEventsOfNewerVersionsAndSystemEventsWithoutActor() {
        String v2 = event("document.deleted", null, data("documentId", doc)).replace("\"version\":1", "\"version\":2");

        service.ingest("document.deleted", v2);

        AuditEvent row = stored();
        assertThat(row.getVersion()).isEqualTo(2);
        assertThat(row.getActorId()).isNull();
        assertThat(row.getUserId()).isNull();
    }

    @Test
    void redeliveryIsNotAnError() {
        when(dao.append(any())).thenReturn(false);

        service.ingest("document.deleted", event("document.deleted", alice, data("documentId", doc)));

        verify(dao).append(any());
    }

    @Test
    void malformedMessagesAreRejectedWithoutEchoingThem() {
        String wrongTopic = event("document.deleted", alice, data("documentId", doc));
        assertThatThrownBy(() -> service.ingest("document.created", wrongTopic)).isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> service.ingest("document.created", "")).isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> service.ingest("document.created", "{\"secret\":\"do-not-echo\"}"))
                .isInstanceOf(MalformedEventException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("do-not-echo"));
        assertThatThrownBy(() -> service.ingest("document.deleted",
                event("document.deleted", alice, data("documentId", "not-a-uuid"))))
                .isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> service.ingest("document.deleted",
                event("document.deleted", alice, Map.of()).replace("\"data\":{}", "\"data\":[1]")))
                .isInstanceOf(MalformedEventException.class);
        verifyNoInteractions(dao);
    }
}
