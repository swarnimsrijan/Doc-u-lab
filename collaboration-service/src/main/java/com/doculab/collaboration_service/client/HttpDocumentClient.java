package com.doculab.collaboration_service.client;

import com.doculab.collaboration_service.config.CollabProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.Map;
import java.util.UUID;

/** Talks to document-service's REST API with the end user's bearer token. */
@Component
public class HttpDocumentClient implements DocumentClient {

    private static final Logger log = LoggerFactory.getLogger(HttpDocumentClient.class);

    private final RestClient restClient;
    private final ObjectMapper json;

    public HttpDocumentClient(RestClient.Builder builder, CollabProperties properties, ObjectMapper json) {
        var timeout = properties.documentService().timeout();
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER).build());
        requestFactory.setReadTimeout(timeout);
        this.restClient = builder.baseUrl(properties.documentService().baseUrl()).requestFactory(requestFactory).build();
        this.json = json;
    }

    @Override
    public DocumentState load(UUID documentId, String token) {
        try {
            JsonNode body = restClient.get()
                    .uri("/api/v1/documents/{id}", documentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(JsonNode.class);
            return toState(body);
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status == 404 || status == 403 || status == 401) {
                throw new DocumentAccessDeniedException();
            }
            log.warn("document-service answered {} when loading a document", status);
            throw new DocumentServiceUnavailableException("status " + status);
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("document-service load failed: {}", e.getClass().getSimpleName());
            throw new DocumentServiceUnavailableException(e.getClass().getSimpleName());
        }
    }

    @Override
    public SaveResult save(UUID documentId, String token, String content, long baseRevision) {
        try {
            JsonNode body = restClient.put()
                    .uri("/api/v1/documents/{id}/content", documentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("content", content, "baseRevision", baseRevision))
                    .retrieve()
                    .body(JsonNode.class);
            return new SaveResult.Saved(toState(body).revision());
        } catch (HttpClientErrorException e) {
            JsonNode error = parse(e.getResponseBodyAsString());
            return switch (e.getStatusCode().value()) {
                case 409 -> error.path("details").has("currentRevision")
                        ? new SaveResult.Conflict(error.path("details").path("currentRevision").asLong())
                        : new SaveResult.Unavailable();
                case 400, 413 -> new SaveResult.Rejected(error.path("errorCode").asText("INVALID_CONTENT"),
                        error.path("errorMessage").asText("The content was rejected."));
                case 401 -> new SaveResult.Unauthorized();
                case 403 -> new SaveResult.NoAccess(false);
                case 404 -> new SaveResult.NoAccess(true);
                default -> {
                    log.warn("document-service answered {} when saving", e.getStatusCode().value());
                    yield new SaveResult.Unavailable();
                }
            };
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("document-service save failed: {}", e.getClass().getSimpleName());
            return new SaveResult.Unavailable();
        }
    }

    private static DocumentState toState(JsonNode body) {
        JsonNode data = body == null ? null : body.path("data");
        if (data == null || !data.path("revision").isNumber() || !data.path("myAccess").isTextual()
                || !data.path("content").isTextual()) {
            throw new DocumentServiceUnavailableException("unexpected response shape");
        }
        return new DocumentState(data.path("content").asText(), data.path("revision").asLong(),
                AccessLevel.valueOf(data.path("myAccess").asText()));
    }

    private JsonNode parse(String body) {
        try {
            return json.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (Exception e) {
            return json.createObjectNode();
        }
    }
}
