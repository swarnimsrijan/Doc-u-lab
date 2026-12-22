package com.doculab.comment_service.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What events carry about a comment's text: a short excerpt and the {@code @usernames} it mentions. */
public final class CommentText {

    public static final int EXCERPT_LENGTH = 280;
    public static final int MAX_MENTIONS = 20;

    /**
     * {@code @name} where name follows user-service's rule ({@code [A-Za-z0-9_]{3,25}}), not inside
     * a word or an email address ({@code a@b.com}).
     */
    private static final Pattern MENTION = Pattern.compile("(?<![A-Za-z0-9_@.])@([A-Za-z0-9_]{3,25})(?![A-Za-z0-9_])");

    private CommentText() {
    }

    /** The first {@link #EXCERPT_LENGTH} characters, whitespace collapsed, with "…" if cut. */
    public static String excerpt(String text) {
        if (text == null) {
            return "";
        }
        String flat = text.strip().replaceAll("\\s+", " ");
        if (flat.length() <= EXCERPT_LENGTH) {
            return flat;
        }
        int end = EXCERPT_LENGTH - 1;
        // Don't split a surrogate pair (emoji).
        if (Character.isHighSurrogate(flat.charAt(end - 1))) {
            end--;
        }
        return flat.substring(0, end) + "…";
    }

    /** Distinct mentioned usernames in order of appearance, lower-cased, at most {@link #MAX_MENTIONS}. */
    public static List<String> mentions(String text) {
        if (text == null) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        Matcher m = MENTION.matcher(text);
        while (m.find() && names.size() < MAX_MENTIONS) {
            names.add(m.group(1).toLowerCase());
        }
        return List.copyOf(names);
    }
}
