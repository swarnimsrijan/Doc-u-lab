package com.doculab.document_service.dto.responses;

import java.time.Instant;
import java.util.UUID;

public record VersionSummaryResponse(
        int versionNumber, String title, String changeSummary, UUID publishedBy, Instant publishedAt, String contentHash) {
}
