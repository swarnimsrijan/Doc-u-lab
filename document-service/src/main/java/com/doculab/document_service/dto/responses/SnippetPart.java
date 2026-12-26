package com.doculab.document_service.dto.responses;

import lombok.Builder;

/** A piece of a search snippet; {@code match} pieces are the words that matched. */
@Builder
public record SnippetPart(String text, boolean match) {
}
