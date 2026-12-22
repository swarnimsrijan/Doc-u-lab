package com.doculab.notification_service.repository;

import com.doculab.notification_service.model.KnownUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface KnownUserRepository extends JpaRepository<KnownUser, UUID> {

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO known_users (user_id, username, email, updated_at) VALUES (:id, :username, :email, :at)
            ON CONFLICT (user_id) DO UPDATE SET username = EXCLUDED.username, email = EXCLUDED.email,
                                                updated_at = EXCLUDED.updated_at
            """)
    void upsert(@Param("id") UUID userId, @Param("username") String username, @Param("email") String email,
                @Param("at") Instant at);

    @Query("SELECT u FROM KnownUser u WHERE lower(u.username) IN :usernames")
    List<KnownUser> findByLowerUsernameIn(@Param("usernames") Collection<String> lowerCaseUsernames);
}
