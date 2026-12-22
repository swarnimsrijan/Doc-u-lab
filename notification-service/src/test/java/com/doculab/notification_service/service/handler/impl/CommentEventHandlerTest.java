package com.doculab.notification_service.service.handler.impl;

import com.doculab.notification_service.dao.DocumentAccessDao;
import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.model.KnownDocument;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.service.NotificationFactory;
import com.doculab.notification_service.service.NotificationService;
import com.doculab.events.EventEnvelope;
import com.doculab.events.EventTypes;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.doculab.notification_service.support.TestEvents.data;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class CommentEventHandlerTest {

    final ObjectMapper json = new ObjectMapper();
    final DocumentAccessDao access = mock(DocumentAccessDao.class);
    final UserDirectoryDao directory = mock(UserDirectoryDao.class);
    final NotificationService notifications = mock(NotificationService.class);
    final CommentEventHandler handler = new CommentEventHandler(access, directory, notifications, new NotificationFactory(), json);

    final UUID doc = UUID.randomUUID();
    final UUID owner = UUID.randomUUID();
    final UUID commenter = UUID.randomUUID();
    final UUID target = UUID.randomUUID();
    final UUID carol = UUID.randomUUID();
    final UUID outsider = UUID.randomUUID();
    /** Who the read model says can see the document. */
    final Set<UUID> canSee = new HashSet<>(Set.of(owner, commenter, target, carol));
    /** Usernames the directory knows. */
    Map<String, UUID> known;

    @BeforeEach
    void setUp() {
        when(access.find(doc)).thenReturn(Optional.of(KnownDocument.builder().documentId(doc).ownerId(owner)
                .title("Plan").updatedAt(Instant.EPOCH).build()));
        when(access.withAccess(eq(doc), anyCollection())).thenAnswer(i -> ((Collection<UUID>) i.getArgument(1)).stream()
                .filter(canSee::contains).collect(Collectors.toSet()));
        known = Map.of("carol", carol, "outsider", outsider, "me", commenter, "owner", owner);
        when(directory.resolveUsernames(anyCollection())).thenAnswer(i -> ((Collection<String>) i.getArgument(0)).stream()
                .filter(known::containsKey).collect(Collectors.toMap(u -> u, known::get)));
        when(directory.find(any())).thenReturn(Optional.empty());
        when(notifications.record(any())).thenReturn(true);
    }

    EventEnvelope event(String type, Map<String, Object> d) {
        return EventEnvelope.builder().eventId(UUID.randomUUID()).type(type).occurredAt(Instant.now())
                .actorId(commenter).data(json.valueToTree(d)).build();
    }

    Map<UUID, NotificationType> recorded() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, atLeast(0)).record(captor.capture());
        return captor.getAllValues().stream().collect(Collectors.toMap(Notification::getRecipientId, Notification::getType));
    }

    @Test
    void newCommentNotifiesOwnerTargetAndMentionedPeopleWhoCanSeeIt() {
        handler.handle(event(EventTypes.COMMENT_CREATED, data("documentId", doc, "commentId", UUID.randomUUID(),
                "commenterId", commenter, "targetUserId", target, "excerpt", "hi @carol",
                "mentions", List.of("carol", "outsider", "me"))));

        assertThat(recorded()).containsOnly(
                Map.entry(owner, NotificationType.COMMENT_ADDED),
                Map.entry(target, NotificationType.COMMENT_ADDED),
                Map.entry(carol, NotificationType.MENTION));
    }

    @Test
    void aMentionWinsOverTheDirectNotification() {
        handler.handle(event(EventTypes.COMMENT_CREATED, data("documentId", doc, "commentId", UUID.randomUUID(),
                "commenterId", commenter, "excerpt", "@owner look", "mentions", List.of("owner"))));

        assertThat(recorded()).containsOnly(Map.entry(owner, NotificationType.MENTION));
    }

    @Test
    void replyNotifiesTheParentAuthorButNotTheOwner() {
        handler.handle(event(EventTypes.COMMENT_REPLIED, data("documentId", doc, "commentId", UUID.randomUUID(),
                "parentId", UUID.randomUUID(), "parentAuthorId", target, "commenterId", commenter, "excerpt", "ok")));

        assertThat(recorded()).containsOnly(Map.entry(target, NotificationType.COMMENT_REPLY));
    }

    @Test
    void replyingToYourselfNotifiesNobody() {
        handler.handle(event(EventTypes.COMMENT_REPLIED, data("documentId", doc, "commentId", UUID.randomUUID(),
                "parentId", UUID.randomUUID(), "parentAuthorId", commenter, "commenterId", commenter, "excerpt", "ok")));

        verify(notifications, never()).record(any());
    }

    @Test
    void someoneWhoLostAccessIsNotNotified() {
        canSee.remove(target);

        handler.handle(event(EventTypes.COMMENT_REPLIED, data("documentId", doc, "commentId", UUID.randomUUID(),
                "parentId", UUID.randomUUID(), "parentAuthorId", target, "commenterId", commenter, "excerpt", "ok")));

        verify(notifications, never()).record(any());
    }

    @Test
    void notificationsCarryTheCommentAndDocumentDetails() {
        UUID commentId = UUID.randomUUID();
        handler.handle(event(EventTypes.COMMENT_CREATED, data("documentId", doc, "commentId", commentId,
                "commenterId", commenter, "excerpt", "x".repeat(400))));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).record(captor.capture());
        Notification n = captor.getValue();
        assertThat(n.getRecipientId()).isEqualTo(owner);
        assertThat(n.getCommentId()).isEqualTo(commentId);
        assertThat(n.getDocumentTitle()).isEqualTo("Plan");
        assertThat(n.getActorId()).isEqualTo(commenter);
        assertThat(n.getExcerpt()).hasSize(300);
    }
}
