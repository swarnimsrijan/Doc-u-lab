package com.doculab.collaboration_service.room;

import com.doculab.collaboration_service.client.AccessLevel;
import com.doculab.collaboration_service.security.AuthenticatedUser;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;

/** One open connection in a room. The user's token is refreshed in place on re-auth. */
public final class Member {

    private final WebSocketSession session;
    private volatile AuthenticatedUser user;
    private volatile AccessLevel access;
    private volatile Long awarenessClientId;
    private volatile Instant accessCheckedAt;

    public Member(WebSocketSession session, AuthenticatedUser user, AccessLevel access, Instant now) {
        this.session = session;
        this.user = user;
        this.access = access;
        this.accessCheckedAt = now;
    }

    public WebSocketSession session() {
        return session;
    }

    public AuthenticatedUser user() {
        return user;
    }

    public void refreshToken(AuthenticatedUser refreshed) {
        if (!refreshed.userId().equals(user.userId())) {
            throw new IllegalArgumentException("token belongs to a different user");
        }
        this.user = refreshed;
    }

    public AccessLevel access() {
        return access;
    }

    public boolean canEdit() {
        return access.canEdit();
    }

    public void access(AccessLevel access, Instant checkedAt) {
        this.access = access;
        this.accessCheckedAt = checkedAt;
    }

    public Instant accessCheckedAt() {
        return accessCheckedAt;
    }

    public Long awarenessClientId() {
        return awarenessClientId;
    }

    public void awarenessClientId(long clientId) {
        this.awarenessClientId = clientId;
    }
}
