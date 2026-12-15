package com.doculab.document_service.enums;

import org.springframework.http.MediaType;

public enum DocumentType {
    JSON("json", "application/json"),
    MARKDOWN("md", "text/markdown"),
    YAML("yaml", "application/yaml"),
    XML("xml", "application/xml"),
    MERMAID("mmd", "text/plain");

    private final String extension;
    private final String mediaType;

    DocumentType(String extension, String mediaType) {
        this.extension = extension;
        this.mediaType = mediaType;
    }

    public String extension() {
        return extension;
    }

    public MediaType mediaType() {
        return MediaType.parseMediaType(mediaType + ";charset=UTF-8");
    }

    /** Content for a new document when none is supplied; always valid for the type. */
    public String emptyContent() {
        return switch (this) {
            case JSON -> "{}";
            case XML -> "<document/>";
            default -> "";
        };
    }
}
