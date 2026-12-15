package com.doculab.comment_service.client;

import com.doculab.comment_service.config.DocuLabProperties;
import com.doculab.comment_service.enums.AccessLevel;
import com.doculab.comment_service.exceptions.ApiException;
import com.doculab.comment_service.security.AuthenticatedUser;
import com.doculab.comment_service.support.StubDocumentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpDocumentAccessClientTest {

    private StubDocumentService stub;
    private HttpDocumentAccessClient client;
    private final AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "alice", false, "tok-123");
    private final UUID doc = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        stub = new StubDocumentService();
        client = new HttpDocumentAccessClient(RestClient.builder(), new DocuLabProperties(
                new DocuLabProperties.Jwt("unused", "unused"),
                new DocuLabProperties.Cors(List.of()),
                new DocuLabProperties.DocumentService(stub.baseUrl(), Duration.ofSeconds(1))));
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    @Test
    void forwardsTheCallersTokenAndReadsAccess() {
        stub.grant(doc, owner, "Bearer tok-123", "EDITOR");

        var access = client.access(user, doc).orElseThrow();

        assertThat(access.level()).isEqualTo(AccessLevel.EDITOR);
        assertThat(access.ownerId()).isEqualTo(owner);
        assertThat(stub.lastAuthorization()).isEqualTo("Bearer tok-123");
    }

    @Test
    void notFoundForbiddenAndUnauthorizedMeanNoAccess() {
        assertThat(client.access(user, doc)).isEmpty();
        stub.forceStatus(403);
        assertThat(client.access(user, doc)).isEmpty();
        stub.forceStatus(401);
        assertThat(client.access(user, doc)).isEmpty();
    }

    @Test
    void serverErrorsFailClosedWith503() {
        stub.forceStatus(500);

        assertThatThrownBy(() -> client.access(user, doc))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatus().value()).isEqualTo(503);
    }

    @Test
    void unreachableServiceFailsClosedWith503() {
        stub.close();

        assertThatThrownBy(() -> client.access(user, doc))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("DOCUMENT_SERVICE_UNAVAILABLE");
    }
}
