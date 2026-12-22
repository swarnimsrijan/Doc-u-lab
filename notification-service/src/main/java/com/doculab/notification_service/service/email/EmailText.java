package com.doculab.notification_service.service.email;

/** Makes names and titles safe and short for subjects and plain-text bodies. */
public final class EmailText {

    private static final int MAX = 120;

    private EmailText() {}

    /** Removes control characters (no header or line injection) and caps the length. */
    public static String clean(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String cleaned = value.replaceAll("\\p{Cntrl}", " ").strip();
        if (cleaned.isEmpty()) {
            return fallback;
        }
        if (cleaned.length() <= MAX) {
            return cleaned;
        }
        int end = Character.isHighSurrogate(cleaned.charAt(MAX - 1)) ? MAX - 1 : MAX;
        return cleaned.substring(0, end) + "…";
    }
}
