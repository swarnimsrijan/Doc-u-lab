package com.doculab.document_service.dto.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** @param baseRevision the revision the client's edit is based on (from the last read) */
public record UpdateContentRequest(@NotNull String content, @NotNull @PositiveOrZero Long baseRevision) {
}
