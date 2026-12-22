package com.doculab.notification_service.dao;

import com.doculab.notification_service.model.KnownUser;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** This service's copy of user-service's users. */
public interface UserDirectoryDao {

    void save(UUID userId, String username, String email, Instant at);

    Optional<KnownUser> find(UUID userId);

    /** Current usernames of the given users that are known. */
    Map<UUID, String> usernames(Collection<UUID> userIds);

    /**
     * Lower-cased username to user id, for usernames that match exactly one known user. Unknown or
     * ambiguous names are left out.
     */
    Map<String, UUID> resolveUsernames(Collection<String> usernames);
}
