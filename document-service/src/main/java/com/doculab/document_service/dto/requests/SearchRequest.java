package com.doculab.document_service.dto.requests;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

/** {@code q} is what the user typed; every word must appear in the title or the content. */
@Builder
public record SearchRequest(@NotBlank @Size(max = 200) String q,
                            @Min(0) Integer page,
                            @Min(1) @Max(MAX_SIZE) Integer size) {

    public static final int MAX_SIZE = 50;
    public static final int DEFAULT_SIZE = 20;

    public SearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
    }
}
