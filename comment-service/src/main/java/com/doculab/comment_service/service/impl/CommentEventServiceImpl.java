package com.doculab.comment_service.service.impl;

import com.doculab.comment_service.dto.events.CommentCreatedEvent;
import com.doculab.comment_service.dto.events.CommentRepliedEvent;
import com.doculab.comment_service.entity.Comment;
import com.doculab.comment_service.service.CommentEventService;
import com.doculab.comment_service.service.CommentText;
import com.doculab.events.DomainEvent;
import com.doculab.events.EventPublisher;
import com.doculab.events.EventTypes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Builds comment payloads and hands them to the outbox, keyed by the document id. */
@Service
@RequiredArgsConstructor
public class CommentEventServiceImpl implements CommentEventService {

    private final EventPublisher events;

    @Override
    public void created(Comment comment) {
        events.publish(DomainEvent.builder()
                .topic(EventTypes.COMMENT_CREATED)
                .key(comment.getDocumentId())
                .actorId(comment.getCommenterId())
                .data(CommentCreatedEvent.builder()
                        .documentId(comment.getDocumentId())
                        .commentId(comment.getCommentId())
                        .commenterId(comment.getCommenterId())
                        .type(comment.getType())
                        .targetUserId(comment.getTargetUserId())
                        .excerpt(CommentText.excerpt(comment.getText()))
                        .mentions(CommentText.mentions(comment.getText()))
                        .build())
                .build());
    }

    @Override
    public void replied(Comment reply, Comment parent) {
        events.publish(DomainEvent.builder()
                .topic(EventTypes.COMMENT_REPLIED)
                .key(reply.getDocumentId())
                .actorId(reply.getCommenterId())
                .data(CommentRepliedEvent.builder()
                        .documentId(reply.getDocumentId())
                        .commentId(reply.getCommentId())
                        .parentId(parent.getCommentId())
                        .parentAuthorId(parent.getCommenterId())
                        .commenterId(reply.getCommenterId())
                        .type(reply.getType())
                        .excerpt(CommentText.excerpt(reply.getText()))
                        .mentions(CommentText.mentions(reply.getText()))
                        .build())
                .build());
    }
}
