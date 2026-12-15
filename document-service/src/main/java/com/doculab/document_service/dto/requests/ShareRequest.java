package com.doculab.document_service.dto.requests;

import com.doculab.document_service.enums.DocumentRole;
import jakarta.validation.constraints.NotNull;

public record ShareRequest(@NotNull DocumentRole role) {
}
