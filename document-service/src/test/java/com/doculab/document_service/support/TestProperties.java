package com.doculab.document_service.support;

import com.doculab.document_service.config.DocuLabProperties;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

public final class TestProperties {

    /** Base64 of a readable test string; not a secret. */
    public static final String SECRET = Base64.getEncoder().encodeToString(
            "doculab-test-only-signing-key-not-a-secret!!".getBytes(StandardCharsets.UTF_8));
    public static final String ISSUER = "doculab-user-service";

    private TestProperties() {}

    public static DocuLabProperties properties(int maxContentBytes) {
        return new DocuLabProperties(
                new DocuLabProperties.Jwt(SECRET, ISSUER),
                new DocuLabProperties.Cors(List.of("http://localhost:5173")),
                new DocuLabProperties.Documents(maxContentBytes));
    }
}
