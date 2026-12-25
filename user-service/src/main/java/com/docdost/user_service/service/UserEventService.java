package com.docdost.user_service.service;

import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;

import java.util.UUID;

/**
 * Announces account changes other services keep a copy of (contract in KafkaTopics.md).
 * Call inside the transaction that makes the change, so the event and the change commit together.
 */
public interface UserEventService {

    void registered(User user);

    /** The username or email changed; sends the current values of both. */
    void updated(User user);

    /** An admin blocked the account. Acted by the admin, keyed by the user. */
    void blocked(User user, UUID adminId);

    /** An admin let a blocked account back in. */
    void unblocked(User user, UUID adminId);

    /** An admin changed the account's global role. */
    void roleUpdated(User user, GlobalUserRoles oldRole, UUID adminId);
}
