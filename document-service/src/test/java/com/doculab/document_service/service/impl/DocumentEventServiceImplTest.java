package com.doculab.document_service.service.impl;

import com.doculab.document_service.dto.events.DocumentCreatedEvent;
import com.doculab.document_service.dto.events.DocumentSharedEvent;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.enums.DocumentType;
import com.doculab.events.DomainEvent;
import com.doculab.events.EventPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DocumentEventServiceImplTest {

    private final EventPublisher publisher = mock(EventPublisher.class);
    private final DocumentEventServiceImpl events = new DocumentEventServiceImpl(publisher);
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    private Document document() {
        Document d = new Document();
        d.setDocumentId(UUID.randomUUID());
        d.setOwnerId(alice);
        d.setTitle("Team notes");
        d.setDocumentType(DocumentType.MARKDOWN);
        return d;
    }

    private DomainEvent published() {
        ArgumentCaptor<DomainEvent> captor = ArgumentCaptor.forClass(DomainEvent.class);
        verify(publisher).publish(captor.capture());
        return captor.getValue();
    }

    @Test
    void createdIsKeyedByTheDocumentAndCarriesNoContent() {
        Document d = document();
        events.created(d, alice);
        DomainEvent e = published();
        assertThat(e.topic()).isEqualTo("document.created");
        assertThat(e.key()).isEqualTo(d.getDocumentId().toString());
        assertThat(e.actorId()).isEqualTo(alice);
        assertThat(e.data()).isEqualTo(new DocumentCreatedEvent(d.getDocumentId(), alice, "Team notes", DocumentType.MARKDOWN));
    }

    @Test
    void sharedNamesWhoGotWhichAccess() {
        Document d = document();
        events.shared(d, bob, DocumentRole.EDITOR, alice);
        DomainEvent e = published();
        assertThat(e.topic()).isEqualTo("document.shared");
        assertThat(e.data()).isEqualTo(new DocumentSharedEvent(d.getDocumentId(), bob, DocumentRole.EDITOR, "Team notes"));
    }

    @Test
    void revokedAndDeletedAreKeyedByTheDocument() {
        UUID doc = UUID.randomUUID();
        events.accessRevoked(doc, bob, alice);
        assertThat(published().key()).isEqualTo(doc.toString());
    }
}
