package com.doculab.comment_service.service;

import com.doculab.comment_service.entity.Comment;

/**
 * Announces new comments and replies (see KafkaTopics.md). Must be called inside the transaction
 * that saves the comment: events go through the transactional outbox.
 */
public interface CommentEventService {

    void created(Comment comment);

    void replied(Comment reply, Comment parent);
}
