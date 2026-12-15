package com.doculab.comment_service.client;

import com.doculab.comment_service.config.DocuLabProperties;
import com.doculab.comment_service.enums.AccessLevel;
import com.doculab.comment_service.exceptions.ApiException;
import com.doculab.comment_service.security.AuthenticatedUser;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.Optional;
import java.util.UUID;

/**
 * Calls {@code GET /api/v1/documents/{id}} on document-service with the caller's own token, so
 * document-service applies its normal access rules. 404/403/401 mean "no access".
 */
@Slf4j
@Component
public class HttpDocumentAccessClient implements DocumentAccessClient {

    private final RestClient restClient;

    public HttpDocumentAccessClient(RestClient.Builder builder, DocuLabProperties properties) {
        var timeout = properties.documentService().timeout();
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER).build());
        requestFactory.setReadTimeout(timeout);
        this.restClient = builder.baseUrl(properties.documentService().baseUrl()).requestFactory(requestFactory).build();
    }

    @Override
    public Optional<DocumentAccess> access(AuthenticatedUser user, UUID documentId) {
        try {
            JsonNode body = restClient.get()
                    .uri("/api/v1/documents/{id}", documentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token())
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode data = body == null ? null : body.path("data");
            if (data == null || data.path("myAccess").isMissingNode()) {
                throw unavailable();
            }
            return Optional.of(new DocumentAccess(
                    AccessLevel.valueOf(data.path("myAccess").asText()),
                    UUID.fromString(data.path("ownerId").asText())));
        } catch (HttpClientErrorException e) {
            HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
            if (status == HttpStatus.NOT_FOUND || status == HttpStatus.FORBIDDEN || status == HttpStatus.UNAUTHORIZED) {
                return Optional.empty();
            }
            log.warn("document-service answered {} for an access check", e.getStatusCode().value());
            throw unavailable();
        } catch (ResourceAccessException e) {
            log.warn("document-service unreachable: {}", e.getClass().getSimpleName());
            throw unavailable();
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("document-service access check failed: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    /** Fail closed: if access can't be checked, the request is refused. */
    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DOCUMENT_SERVICE_UNAVAILABLE",
                "Document access could not be checked. Try again shortly.");
    }
}
