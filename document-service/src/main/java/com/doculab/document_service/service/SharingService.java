package com.doculab.document_service.service;

import com.doculab.document_service.dto.responses.CollaboratorResponse;
import com.doculab.document_service.enums.DocumentRole;
import com.doculab.document_service.security.AuthenticatedUser;

import java.util.List;
import java.util.UUID;

public interface SharingService {
    /** Anyone with access can see who else has it. */
    List<CollaboratorResponse> collaborators(AuthenticatedUser user, UUID documentId);
    /** Grants or changes a share. Needs OWNER (or admin). */
    CollaboratorResponse share(AuthenticatedUser user, UUID documentId, UUID targetUserId, DocumentRole role);
    /** Removes a share. The owner (or admin) can remove anyone; a collaborator can remove themselves. */
    void revoke(AuthenticatedUser user, UUID documentId, UUID targetUserId);
}
