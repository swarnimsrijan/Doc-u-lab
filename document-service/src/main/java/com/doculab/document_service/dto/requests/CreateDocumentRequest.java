package com.doculab.document_service.dto.requests;

import com.doculab.document_service.enums.DocumentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param title   optional; a random meme name is used when blank
 * @param content optional; an empty document of the given type when null
 */
public record CreateDocumentRequest(
        @Size(max = 255) String title,
        @NotNull DocumentType type,
        String content) {
}
