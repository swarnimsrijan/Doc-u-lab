package com.doculab.notification_service.service.handler.impl;

import com.doculab.notification_service.dao.DocumentAccessDao;
import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.dto.event.CommentPayload;
import com.doculab.notification_service.model.KnownDocument;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.NotificationFactory;
import com.doculab.notification_service.service.NotificationService;
import com.doculab.notification_service.service.handler.EventHandler;
import com.doculab.events.EventEnvelope;
import com.doculab.events.EventTypes;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Who hears about a comment:
 * <ul>
 *   <li>everyone it @mentions ({@code MENTION});</li>
 *   <li>a new comment: the document owner and the user it is addressed to ({@code COMMENT_ADDED});</li>
 *   <li>a reply: the author of the comment replied to ({@code COMMENT_REPLY}).</li>
 * </ul>
 * Each person gets one notification, a mention winning over the others. The commenter is never
 * notified, and nobody is unless they can currently see the document (so an unknown document
 * notifies no one).
 */
@Component
@RequiredArgsConstructor
public class CommentEventHandler implements EventHandler {

    /** comment-service sends at most 20; more is ignored. */
    static final int MAX_MENTIONS = 20;

    private final DocumentAccessDao access;
    private final UserDirectoryDao directory;
    private final NotificationService notifications;
    private final NotificationFactory factory;
    private final ObjectMapper json;

    @Override
    public Set<String> topics() {
        return Set.of(EventTypes.COMMENT_CREATED, EventTypes.COMMENT_REPLIED);
    }

    @Override
    public void handle(EventEnvelope event) {
        CommentPayload comment = event.dataAs(json, CommentPayload.class);
        boolean reply = EventTypes.COMMENT_REPLIED.equals(event.type());

        Set<UUID> mentioned = new LinkedHashSet<>(directory.resolveUsernames(
                comment.mentions().stream().filter(Objects::nonNull).limit(MAX_MENTIONS).toList()).values());
        Optional<KnownDocument> document = access.find(comment.documentId());
        Set<UUID> direct = new LinkedHashSet<>();
        if (reply) {
            direct.add(comment.parentAuthorId());
        } else {
            document.map(KnownDocument::getOwnerId).ifPresent(direct::add);
            direct.add(comment.targetUserId());
        }
        direct.remove(null);

        Set<UUID> candidates = new LinkedHashSet<>(mentioned);
        candidates.addAll(direct);
        candidates.remove(comment.commenterId());
        Set<UUID> allowed = access.withAccess(comment.documentId(), candidates);
        if (allowed.isEmpty()) {
            return;
        }

        NotificationType directType = reply ? NotificationType.COMMENT_REPLY : NotificationType.COMMENT_ADDED;
        Stream.concat(
                        mentioned.stream().map(id -> new Recipient(id, NotificationType.MENTION)),
                        direct.stream().filter(id -> !mentioned.contains(id)).map(id -> new Recipient(id, directType)))
                .filter(r -> allowed.contains(r.userId()))
                .forEach(r -> notifications.record(factory.comment(r.type(), event.eventId(), r.userId(), comment,
                        document.orElse(null))));
    }

    private record Recipient(UUID userId, NotificationType type) {
    }
}
