package com.doculab.document_service.service;

import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentPermission;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.exceptions.ApiException;
import com.doculab.document_service.repository.DocumentPermissionRepository;
import com.doculab.document_service.repository.DocumentRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentAccessServiceTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentPermissionRepository permissions = mock(DocumentPermissionRepository.class);
    private final DocumentAccessService access = new DocumentAccessService(documents, permissions);

    private final AuthenticatedUser owner = new AuthenticatedUser(UUID.randomUUID(), "owner", false);
    private final AuthenticatedUser editor = new AuthenticatedUser(UUID.randomUUID(), "editor", false);
    private final AuthenticatedUser reader = new AuthenticatedUser(UUID.randomUUID(), "reader", false);
    private final AuthenticatedUser stranger = new AuthenticatedUser(UUID.randomUUID(), "stranger", false);
    private final AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin", true);
    private final Document document = new Document();

    @BeforeEach
    void setUp() {
        document.setDocumentId(UUID.randomUUID());
        document.setOwnerId(owner.userId());
        when(documents.findByDocumentIdAndDeletedAtIsNull(document.getDocumentId())).thenReturn(Optional.of(document));
        when(permissions.findByDocumentIdAndUserId(any(), any())).thenReturn(Optional.empty());
        share(editor, DocumentRole.EDITOR);
        share(reader, DocumentRole.READER);
    }

    private void share(AuthenticatedUser user, DocumentRole role) {
        DocumentPermission p = new DocumentPermission();
        p.setRole(role);
        when(permissions.findByDocumentIdAndUserId(document.getDocumentId(), user.userId())).thenReturn(Optional.of(p));
    }

    private int status(AuthenticatedUser user, AccessLevel required) {
        try {
            access.require(document.getDocumentId(), user, required);
            return 200;
        } catch (ApiException e) {
            return e.getStatus().value();
        }
    }

    @Test
    void levels() {
        assertThat(access.resolve(document, owner)).contains(AccessLevel.OWNER);
        assertThat(access.resolve(document, editor)).contains(AccessLevel.EDITOR);
        assertThat(access.resolve(document, reader)).contains(AccessLevel.READER);
        assertThat(access.resolve(document, admin)).contains(AccessLevel.ADMIN);
        assertThat(access.resolve(document, stranger)).isEmpty();
    }

    @Test
    void permissionMatrix() {
        assertThat(status(reader, AccessLevel.READER)).isEqualTo(200);
        assertThat(status(reader, AccessLevel.EDITOR)).isEqualTo(403);
        assertThat(status(editor, AccessLevel.EDITOR)).isEqualTo(200);
        assertThat(status(editor, AccessLevel.OWNER)).isEqualTo(403);
        assertThat(status(owner, AccessLevel.OWNER)).isEqualTo(200);
        assertThat(status(admin, AccessLevel.OWNER)).isEqualTo(200);
    }

    @Test
    void strangerGets404NotForbidden() {
        assertThat(status(stranger, AccessLevel.READER)).isEqualTo(404);
    }

    @Test
    void deletedOrMissingDocumentIs404EvenForAdmin() {
        assertThatThrownBy(() -> access.require(UUID.randomUUID(), admin, AccessLevel.READER))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus().value()).isEqualTo(404));
    }
}
