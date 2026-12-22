package com.doculab.notification_service.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

/** Notifications to mark read. Ids that aren't the caller's are ignored. */
@Builder
public record MarkReadRequest(@NotEmpty @Size(max = 100) List<@NotNull UUID> ids) {
}
