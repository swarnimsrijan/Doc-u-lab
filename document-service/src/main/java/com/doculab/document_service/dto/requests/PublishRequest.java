package com.doculab.document_service.dto.requests;

import jakarta.validation.constraints.Size;

public record PublishRequest(@Size(max = 500) String changeSummary) {
}
