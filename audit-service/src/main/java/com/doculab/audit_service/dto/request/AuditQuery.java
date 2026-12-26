package com.doculab.audit_service.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

/**
 * Filters of the audit list; all optional and combined with AND.
 *
 * @param type       an event type, e.g. {@code document.shared}
 * @param actorId    who did it
 * @param documentId the document it was about
 * @param userId     the account it was about (registrations, blocks, role changes, shares)
 * @param from       occurred at or after (inclusive)
 * @param to         occurred before (exclusive)
 */
@Builder
public record AuditQuery(@Pattern(regexp = "[a-z]+(\\.[a-z]+)+") String type,
                         UUID actorId, UUID documentId, UUID userId, Instant from, Instant to,
                         @Min(0) Integer page, @Min(1) @Max(MAX_SIZE) Integer size) {

    public static final int MAX_SIZE = 100;
    public static final int DEFAULT_SIZE = 50;

    public AuditQuery {
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
    }

    @AssertTrue(message = "from must be before to")
    public boolean isRangeOrdered() {
        return from == null || to == null || from.isBefore(to);
    }
}
