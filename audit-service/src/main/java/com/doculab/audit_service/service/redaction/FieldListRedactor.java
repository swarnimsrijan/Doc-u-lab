package com.doculab.audit_service.service.redaction;

import com.doculab.audit_service.config.AuditProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Drops the configured top-level fields ({@code doculab.audit.redacted-fields}, by default the
 * email address and the comment excerpt) from every event, whatever its type.
 */
@Component
public class FieldListRedactor implements EventDataRedactor {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private final Set<String> fields;
    private final ObjectMapper json;

    public FieldListRedactor(AuditProperties properties, ObjectMapper json) {
        this.fields = properties.redactedFields();
        this.json = json;
    }

    @Override
    public Map<String, Object> redact(String type, JsonNode data) {
        ObjectNode copy = ((ObjectNode) data).deepCopy();
        copy.remove(fields);
        return json.convertValue(copy, MAP);
    }
}
