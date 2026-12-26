package com.doculab.document_service.search;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns what someone typed into a Postgres {@code tsquery}: every word must match, and the last
 * letters can still be missing ({@code plan} finds "plans"). Only letters and digits survive, so
 * tsquery operators typed by the user ({@code & | ! : *} and parentheses) can't change the query.
 */
public final class SearchQueryParser {

    public static final int MAX_TERMS = 8;
    public static final int MAX_TERM_LENGTH = 50;

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    private SearchQueryParser() {}

    /** @return the tsquery text, or empty if nothing searchable was typed */
    public static Optional<String> toTsQuery(String input) {
        if (input == null) {
            return Optional.empty();
        }
        Matcher words = WORD.matcher(input.toLowerCase(Locale.ROOT));
        String query = Stream.iterate(words.find(), found -> found, found -> words.find())
                .map(found -> words.group())
                .map(w -> w.length() > MAX_TERM_LENGTH ? w.substring(0, MAX_TERM_LENGTH) : w)
                .distinct()
                .limit(MAX_TERMS)
                .map(w -> w + ":*")
                .collect(Collectors.joining(" & "));
        return query.isEmpty() ? Optional.empty() : Optional.of(query);
    }
}
