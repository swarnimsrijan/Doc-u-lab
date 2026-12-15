package com.doculab.document_service.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Validated
@ConfigurationProperties(prefix = "doculab")
public record DocuLabProperties(@NotNull Jwt jwt, @NotNull Cors cors, @NotNull Documents documents) {

    /** Shared HS256 key (base64, at least 32 bytes) and issuer of user-service tokens. */
    public record Jwt(@NotBlank String secret, @NotBlank String issuer) {
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : allowedOrigins;
        }
    }

    public record Documents(@Positive int maxContentBytes) {
    }
}
