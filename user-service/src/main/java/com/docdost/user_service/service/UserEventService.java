package com.docdost.user_service.service;

import com.docdost.user_service.entity.User;

/**
 * Announces account changes other services keep a copy of (contract in KafkaTopics.md).
 * Call inside the transaction that makes the change, so the event and the change commit together.
 */
public interface UserEventService {

    void registered(User user);

    /** The username or email changed; sends the current values of both. */
    void updated(User user);
}
