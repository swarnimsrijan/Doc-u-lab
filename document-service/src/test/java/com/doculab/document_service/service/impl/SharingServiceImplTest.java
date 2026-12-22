package com.doculab.document_service.service.impl;

import com.doculab.document_service.entity.Document;
import com.doculab.document_service.entity.DocumentPermission;
import com.doculab.document_service.enums.AccessLevel;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.exceptions.ApiException;
import com.doculab.document_service.repository.DocumentPermissionRepository;
import com.doculab.document_service.security.AuthenticatedUser;
import com.doculab.document_service.service.DocumentAccessService;
import org.junit.jupiter.api.BeforeEach;
import com.doculab.document_service.service.DocumentEventService;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SharingServiceImplTest {

    private final DocumentAccessService access = mock(DocumentAccessService.class);
    private final DocumentPermissionRepository permissions = mock(DocumentPermissionRepository.class);
    private final DocumentEventService events = mock(DocumentEventService.class);
    private final SharingServiceImpl sharing = new SharingServiceImpl(access, permissions, events);

    private final AuthenticatedUser owner = new AuthenticatedUser(UUID.randomUUID(), "owner", false);
    private final UUID bob = UUID.randomUUID();
    private final Document document = new Document();

    @BeforeEach
    void setUp() {
        document.setDocumentId(UUID.randomUUID());
        document.setOwnerId(owner.userId());
        when(access.require(eqDoc(), any(), any())).thenReturn(new DocumentAccessService.Access(document, AccessLevel.OWNER));
        when(permissions.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private UUID eqDoc() {
        return org.mockito.ArgumentMatchers.eq(document.getDocumentId());
    }

    @Test
    void shareCreatesThenUpdatesTheSameRow() {
        when(permissions.findByDocumentIdAndUserId(document.getDocumentId(), bob)).thenReturn(Optional.empty());
        assertThat(sharing.share(owner, document.getDocumentId(), bob, DocumentRole.READER).access()).isEqualTo(AccessLevel.READER);

        DocumentPermission existing = new DocumentPermission();
        existing.setUserId(bob);
        existing.setRole(DocumentRole.READER);
        when(permissions.findByDocumentIdAndUserId(document.getDocumentId(), bob)).thenReturn(Optional.of(existing));
        assertThat(sharing.share(owner, document.getDocumentId(), bob, DocumentRole.EDITOR).access()).isEqualTo(AccessLevel.EDITOR);
        assertThat(existing.getRole()).isEqualTo(DocumentRole.EDITOR);
        verify(access, times(2)).require(document.getDocumentId(), owner, AccessLevel.OWNER);
    }

    @Test
    void cannotShareWithTheOwner() {
        assertThatThrownBy(() -> sharing.share(owner, document.getDocumentId(), owner.userId(), DocumentRole.EDITOR))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("CANNOT_SHARE_WITH_OWNER");
    }

    @Test
    void collaboratorCanLeaveWithReaderAccessButRevokingOthersNeedsOwner() {
        AuthenticatedUser bobUser = new AuthenticatedUser(bob, "bob", false);
        when(permissions.findByDocumentIdAndUserId(any(), any())).thenReturn(Optional.of(new DocumentPermission()));

        sharing.revoke(bobUser, document.getDocumentId(), bob);
        verify(access).require(document.getDocumentId(), bobUser, AccessLevel.READER);

        sharing.revoke(bobUser, document.getDocumentId(), UUID.randomUUID());
        verify(access).require(document.getDocumentId(), bobUser, AccessLevel.OWNER);
    }

    @Test
    void revokingAMissingShareIs404() {
        when(permissions.findByDocumentIdAndUserId(any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sharing.revoke(owner, document.getDocumentId(), bob))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("SHARE_NOT_FOUND");
    }
}
