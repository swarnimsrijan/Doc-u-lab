package com.docdost.user_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Bootstrap for the first admins: users who register with one of these emails get the ADMIN role.
 * Set with {@code ADMIN_EMAILS=a@example.com,b@example.com}; empty by default.
 */
@ConfigurationProperties(prefix = "doculab.admin")
public record AdminProperties(List<String> emails) {

    public AdminProperties {
        emails = emails == null ? List.of() : emails;
    }

    public boolean isAdminEmail(String normalisedEmail) {
        return normalisedSet().contains(normalisedEmail);
    }

    private Set<String> normalisedSet() {
        return emails.stream()
                .map(e -> e.trim().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
