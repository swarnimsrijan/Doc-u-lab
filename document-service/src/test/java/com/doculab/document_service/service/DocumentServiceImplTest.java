package com.doculab.document_service.service;

import com.doculab.document_service.content.ContentValidator;
import com.doculab.document_service.content.MemeNameGenerator;
import com.doculab.document_service.dto.requests.CreateDocumentRequest;
import com.doculab.document_service.dto.requests.UpdateContentRequest;
import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentContent;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentType;
import com.doculab.document_service.exceptions.ApiException;
import com.doculab.document_service.repository.DocumentContentRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.impl.DocumentServiceImpl;
import com.doculab.document_service.service.DocumentEventService;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocumentServiceImplTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentContentRepository contents = mock(DocumentContentRepository.class);
    private final DocumentAccessService access = mock(DocumentAccessService.class);
    private final ContentValidator validator = mock(ContentValidator.class);
    private final MemeNameGenerator memeNames = mock(MemeNameGenerator.class);
    private final DocumentEventService events = mock(DocumentEventService.class);
    private final DocumentServiceImpl service = new DocumentServiceImpl(documents, contents, access, validator, memeNames, events);
    private final AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "alice", false);

    @Test
    void createWithoutTitleOrContentUsesMemeNameAndEmptyContent() {
        when(memeNames.next()).thenReturn("Sneaky Pickle 42");
        when(documents.saveAndFlush(any())).thenAnswer(i -> {
            Document d = i.getArgument(0);
            d.setDocumentId(UUID.randomUUID());
            return d;
        });
        when(contents.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.create(user, new CreateDocumentRequest("  ", DocumentType.JSON, null));

        assertThat(response.title()).isEqualTo("Sneaky Pickle 42");
        assertThat(response.content()).isEqualTo("{}");
        assertThat(response.ownerId()).isEqualTo(user.userId());
        assertThat(response.myAccess()).isEqualTo(AccessLevel.OWNER);
        assertThat(response.revision()).isZero();
        verify(validator).validate(DocumentType.JSON, "{}");
    }

    @Test
    void staleRevisionIsAConflictCarryingTheCurrentRevision() {
        UUID id = UUID.randomUUID();
        Document d = new Document();
        d.setDocumentId(id);
        d.setDocumentType(DocumentType.MARKDOWN);
        when(access.require(id, user, AccessLevel.EDITOR)).thenReturn(new DocumentAccessService.Access(d, AccessLevel.EDITOR));
        when(contents.updateIfRevision(eq(id), eq(3L), anyString(), anyString(), any(), any())).thenReturn(0);
        DocumentContent current = new DocumentContent();
        current.setRevision(5);
        when(contents.findById(id)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service.updateContent(user, id, new UpdateContentRequest("x", 3L)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(((ApiException) e).getErrorCode()).isEqualTo("EDIT_CONFLICT");
                    assertThat(((ApiException) e).getDetails()).isEqualTo(Map.of("currentRevision", 5L));
                });
    }

    @Test
    void invalidContentIsNeverWritten() {
        UUID id = UUID.randomUUID();
        Document d = new Document();
        d.setDocumentType(DocumentType.JSON);
        when(access.require(id, user, AccessLevel.EDITOR)).thenReturn(new DocumentAccessService.Access(d, AccessLevel.EDITOR));
        doThrow(new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "INVALID_CONTENT", "bad"))
                .when(validator).validate(DocumentType.JSON, "{");

        assertThatThrownBy(() -> service.updateContent(user, id, new UpdateContentRequest("{", 0L)))
                .isInstanceOf(ApiException.class);
        verify(contents, never()).updateIfRevision(any(), anyLong(), any(), any(), any(), any());
    }
}
