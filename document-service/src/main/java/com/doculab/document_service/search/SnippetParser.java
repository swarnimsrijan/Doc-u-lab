package com.doculab.document_service.search;

import com.doculab.document_service.dto.responses.SnippetPart;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a {@code ts_headline} result, whose matches are wrapped in {@link #START}/{@link #STOP},
 * into plain-text parts, so clients can highlight without rendering HTML. The markers are control
 * characters that the content itself can't usefully contain; any stray ones are dropped.
 */
public final class SnippetParser {

    public static final char START = '\u0002';
    public static final char STOP = '\u0003';
    /** Stands in for '<' while Postgres builds the headline (a private-use character). */
    public static final char LESS_THAN = '\uE000';

    private SnippetParser() {}

    public static List<SnippetPart> parse(String headline) {
        List<SnippetPart> parts = new ArrayList<>();
        if (headline == null) {
            return parts;
        }
        StringBuilder text = new StringBuilder();
        boolean match = false;
        for (char ch : headline.toCharArray()) {
            if (ch == START || ch == STOP) {
                flush(parts, text, match);
                match = ch == START;
            } else {
                text.append(ch == LESS_THAN ? '<' : ch);
            }
        }
        flush(parts, text, match);
        return parts;
    }

    private static void flush(List<SnippetPart> parts, StringBuilder text, boolean match) {
        if (!text.isEmpty()) {
            parts.add(SnippetPart.builder().text(text.toString()).match(match).build());
            text.setLength(0);
        }
    }
}
