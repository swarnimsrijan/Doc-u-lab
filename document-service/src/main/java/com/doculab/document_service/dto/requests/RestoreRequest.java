package com.doculab.document_service.dto.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** @param baseRevision the working-copy revision the client last saw; restoring overwrites it */
public record RestoreRequest(@NotNull @PositiveOrZero Long baseRevision) {
}
