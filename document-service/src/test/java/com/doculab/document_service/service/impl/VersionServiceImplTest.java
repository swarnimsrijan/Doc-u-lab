package com.doculab.document_service.service.impl;

import com.doculab.document_service.dto.requests.PublishRequest;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentContent;
import com.doculab.document_service.entity.DocumentVersion;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentStatus;
import com.doculab.document_service.exceptions.ApiException;
import com.doculab.document_service.repository.DocumentContentRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.repository.DocumentVersionRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentAccessService;
import com.doculab.document_service.service.DocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VersionServiceImplTest {

    private final DocumentAccessService access = mock(DocumentAccessService.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentContentRepository contents = mock(DocumentContentRepository.class);
    private final DocumentVersionRepository versions = mock(DocumentVersionRepository.class);
    private final VersionServiceImpl service =
            new VersionServiceImpl(access, documents, contents, versions, mock(DocumentService.class));
    private final AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "alice", false);
    private final Document document = new Document();
    private final DocumentContent content = new DocumentContent();

    @BeforeEach
    void setUp() {
        document.setDocumentId(UUID.randomUUID());
        document.setTitle("Spec");
        content.setContent("text");
        content.setContentHash("hash-1");
        when(documents.lockForUpdate(document.getDocumentId())).thenReturn(Optional.of(document));
        when(access.require(document.getDocumentId(), user, AccessLevel.EDITOR))
                .thenReturn(new DocumentAccessService.Access(document, AccessLevel.EDITOR));
        when(contents.findById(document.getDocumentId())).thenReturn(Optional.of(content));
        when(versions.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void firstPublishIsVersionOneAndMarksPublished() {
        var summary = service.publish(user, document.getDocumentId(), new PublishRequest("  initial "));

        ArgumentCaptor<DocumentVersion> saved = ArgumentCaptor.forClass(DocumentVersion.class);
        verify(versions).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getVersionNumber()).isEqualTo(1);
        assertThat(saved.getValue().getContent()).isEqualTo("text");
        assertThat(saved.getValue().getChangeSummary()).isEqualTo("initial");
        assertThat(summary.versionNumber()).isEqualTo(1);
        assertThat(document.getCurrentVersion()).isEqualTo(1);
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PUBLISHED);
    }

    @Test
    void lockIsTakenBeforeTheAccessCheckReadsTheDocument() {
        service.publish(user, document.getDocumentId(), new PublishRequest(null));

        InOrder order = inOrder(documents, access);
        order.verify(documents).lockForUpdate(document.getDocumentId());
        order.verify(access).require(document.getDocumentId(), user, AccessLevel.EDITOR);
    }

    @Test
    void unchangedSinceLatestVersionIsRejected() {
        document.setCurrentVersion(3);
        DocumentVersion latest = new DocumentVersion();
        latest.setContentHash("hash-1");
        latest.setTitle("Spec");
        when(versions.findByDocumentIdAndVersionNumber(document.getDocumentId(), 3)).thenReturn(Optional.of(latest));

        assertThatThrownBy(() -> service.publish(user, document.getDocumentId(), new PublishRequest(null)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("NOTHING_TO_PUBLISH");
        verify(versions, never()).saveAndFlush(any());
    }
}
