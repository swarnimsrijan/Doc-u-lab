package com.doculab.comment_service.service.impl;

import com.doculab.comment_service.client.DocumentAccessClient;
import com.doculab.comment_service.client.DocumentAccessClient.DocumentAccess;
import com.doculab.comment_service.dto.requests.CreateCommentRequest;
import com.doculab.comment_service.dto.requests.EditCommentRequest;
import com.doculab.comment_service.dto.requests.ReplyRequest;
import com.doculab.comment_service.entity.Comment;
import com.doculab.comment_service.enums.AccessLevel;
import com.doculab.comment_service.enums.CommentType;
import com.doculab.comment_service.exceptions.ApiException;
import com.doculab.comment_service.repository.CommentRepository;
import com.doculab.comment_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import com.doculab.comment_service.service.CommentEventService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class CommentServiceImplTest {

    private final CommentRepository repository = mock(CommentRepository.class);
    private final DocumentAccessClient documents = mock(DocumentAccessClient.class);
    private final CommentEventService events = mock(CommentEventService.class);
    private final CommentServiceImpl service = new CommentServiceImpl(repository, documents, events);
    private final UUID doc = UUID.randomUUID();
    private final AuthenticatedUser alice = new AuthenticatedUser(UUID.randomUUID(), "alice", false, "t1");
    private final AuthenticatedUser bob = new AuthenticatedUser(UUID.randomUUID(), "bob", false, "t2");

    @BeforeEach
    void setUp() {
        when(repository.saveAndFlush(any())).thenAnswer(i -> {
            Comment c = i.getArgument(0);
            if (c.getCommentId() == null) {
                c.setCommentId(UUID.randomUUID());
            }
            if (c.getCreatedAt() == null) {
                c.setCreatedAt(Instant.now());
                c.setUpdatedAt(c.getCreatedAt());
            }
            return c;
        });
        when(documents.access(alice, doc)).thenReturn(Optional.of(new DocumentAccess(AccessLevel.READER, UUID.randomUUID())));
        when(documents.access(bob, doc)).thenReturn(Optional.of(new DocumentAccess(AccessLevel.OWNER, bob.userId())));
    }

    private Comment existing(AuthenticatedUser author, int depth) {
        Comment c = new Comment();
        c.setCommentId(UUID.randomUUID());
        c.setDocumentId(doc);
        c.setCommenterId(author.userId());
        c.setType(CommentType.BUG);
        c.setSegmentId("block-1");
        c.setDepth(depth);
        c.setText("orig");
        c.setCreatedAt(Instant.now());
        c.setUpdatedAt(c.getCreatedAt());
        when(repository.findByCommentIdAndDocumentId(c.getCommentId(), doc)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void aKnownIdempotencyKeyReturnsTheEarlierCommentWithoutWritingOrPublishing() {
        Comment earlier = existing(alice, 0);
        UUID key = UUID.randomUUID();
        when(repository.findByCommenterIdAndIdempotencyKey(alice.userId(), key)).thenReturn(Optional.of(earlier));

        var node = service.create(alice, doc, new CreateCommentRequest("orig", CommentType.BUG, null, null), key);

        assertThat(node.commentId()).isEqualTo(earlier.getCommentId());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    void aNewIdempotencyKeyIsStoredWithTheComment() {
        UUID key = UUID.randomUUID();
        when(repository.findByCommenterIdAndIdempotencyKey(alice.userId(), key)).thenReturn(Optional.empty());
        service.create(alice, doc, new CreateCommentRequest("hi", CommentType.DOUBT, null, null), key);
        verify(repository).saveAndFlush(argThat(c -> key.equals(c.getIdempotencyKey())));
        verify(events).created(any());
    }

    @Test
    void noDocumentAccessIs404AndNothingIsWritten() {
        AuthenticatedUser stranger = new AuthenticatedUser(UUID.randomUUID(), "x", false, "t3");
        when(documents.access(stranger, doc)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(stranger, doc, new CreateCommentRequest("hi", CommentType.DOUBT, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatus().value()).isEqualTo(404);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void replyInheritsTypeAndSegmentAndTargetsTheParentAuthor() {
        Comment parent = existing(bob, 2);

        var reply = service.reply(alice, doc, parent.getCommentId(), new ReplyRequest(" thanks ", null));

        assertThat(reply.type()).isEqualTo(CommentType.BUG);
        assertThat(reply.segmentId()).isEqualTo("block-1");
        assertThat(reply.targetUserId()).isEqualTo(bob.userId());
        assertThat(reply.parentId()).isEqualTo(parent.getCommentId());
        assertThat(reply.text()).isEqualTo("thanks");
    }

    @Test
    void repliesAreDepthLimitedAndNotAllowedOnDeletedComments() {
        Comment deep = existing(bob, CommentServiceImpl.MAX_DEPTH);
        assertThatThrownBy(() -> service.reply(alice, doc, deep.getCommentId(), new ReplyRequest("x", null)))
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("THREAD_TOO_DEEP");

        Comment gone = existing(bob, 0);
        gone.setDeletedAt(Instant.now());
        assertThatThrownBy(() -> service.reply(alice, doc, gone.getCommentId(), new ReplyRequest("x", null)))
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("COMMENT_DELETED");
    }

    @Test
    void onlyTheAuthorEdits() {
        Comment c = existing(alice, 0);

        assertThat(service.edit(alice, doc, c.getCommentId(), new EditCommentRequest("new")).text()).isEqualTo("new");
        assertThatThrownBy(() -> service.edit(bob, doc, c.getCommentId(), new EditCommentRequest("hijack")))
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("NOT_AUTHOR");
    }

    @Test
    void authorOrOwnerDeletesOthersCannot() {
        Comment byBob = existing(bob, 0);
        assertThatThrownBy(() -> service.delete(alice, doc, byBob.getCommentId()))
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("CANNOT_DELETE");

        Comment byAlice = existing(alice, 0);
        service.delete(bob, doc, byAlice.getCommentId());   // bob owns the document
        assertThat(byAlice.isDeleted()).isTrue();
        assertThat(byAlice.getText()).isNull();
    }

    @Test
    void commentFromAnotherDocumentIsNotFound() {
        assertThatThrownBy(() -> service.edit(alice, doc, UUID.randomUUID(), new EditCommentRequest("x")))
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("COMMENT_NOT_FOUND");
    }
}
