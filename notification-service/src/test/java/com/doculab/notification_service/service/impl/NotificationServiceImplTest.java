package com.doculab.notification_service.service.impl;

import com.doculab.notification_service.dao.NotificationDao;
import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.dto.request.MarkReadRequest;
import com.doculab.notification_service.dto.request.NotificationQuery;
import com.doculab.notification_service.exceptions.ApiException;
import com.doculab.notification_service.model.Notification;
import com.doculab.notification_service.model.NotificationType;
import com.doculab.notification_service.security.AuthenticatedUser;
import com.doculab.notification_service.service.NotificationObserver;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationServiceImplTest {

    static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    final NotificationDao dao = mock(NotificationDao.class);
    final NotificationObserver observer = mock(NotificationObserver.class);
    final NotificationServiceImpl service = new NotificationServiceImpl(dao, mock(UserDirectoryDao.class), List.of(observer),
            Clock.fixed(NOW, ZoneOffset.UTC));
    final AuthenticatedUser alice = new AuthenticatedUser(UUID.randomUUID(), "alice", false);

    @Test
    void recordAssignsIdAndTimeAndStartsUnread() {
        when(dao.saveIfAbsent(any())).thenReturn(true);
        Notification draft = Notification.builder().recipientId(alice.userId()).type(NotificationType.MENTION)
                .sourceEventId(UUID.randomUUID()).readAt(Instant.EPOCH).build();

        assertThat(service.record(draft)).isTrue();

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(dao).saveIfAbsent(saved.capture());
        assertThat(saved.getValue().getNotificationId()).isNotNull();
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getValue().isRead()).isFalse();
        assertThat(saved.getValue().getSourceEventId()).isEqualTo(draft.getSourceEventId());
        verify(observer).created(saved.getValue());
    }

    @Test
    void observersAreNotToldAboutRedeliveries() {
        when(dao.saveIfAbsent(any())).thenReturn(false);

        assertThat(service.record(Notification.builder().recipientId(alice.userId()).type(NotificationType.MENTION)
                .sourceEventId(UUID.randomUUID()).build())).isFalse();
        verifyNoInteractions(observer);
    }

    @Test
    void recordNeedsRecipientTypeAndSourceEvent() {
        assertThatThrownBy(() -> service.record(Notification.builder().type(NotificationType.MENTION)
                .sourceEventId(UUID.randomUUID()).build())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.record(Notification.builder().recipientId(alice.userId())
                .sourceEventId(UUID.randomUUID()).build())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.record(Notification.builder().recipientId(alice.userId())
                .type(NotificationType.MENTION).build())).isInstanceOf(NullPointerException.class);
        verifyNoInteractions(dao);
    }

    @Test
    void markingSomeoneElsesNotificationIsNotFound() {
        UUID theirs = UUID.randomUUID();
        when(dao.belongsTo(theirs, alice.userId())).thenReturn(false);

        assertThatThrownBy(() -> service.markRead(alice, theirs))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getErrorCode()).isEqualTo("NOTIFICATION_NOT_FOUND"));
        verify(dao, never()).markRead(any(), anyCollection(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void bulkMarkReadIsScopedToTheCallerAndDropsDuplicates() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        when(dao.markRead(eq(alice.userId()), anyCollection(), eq(NOW))).thenReturn(2);
        when(dao.countUnread(alice.userId())).thenReturn(3L);

        var response = service.markRead(alice, MarkReadRequest.builder().ids(List.of(a, b, a)).build());

        assertThat(response.marked()).isEqualTo(2);
        assertThat(response.unread()).isEqualTo(3);
        ArgumentCaptor<Collection<UUID>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(dao).markRead(eq(alice.userId()), ids.capture(), eq(NOW));
        assertThat(ids.getValue()).containsExactly(a, b);
    }

    @Test
    void queryDefaults() {
        NotificationQuery query = NotificationQuery.builder().build();
        assertThat(query.unreadOnly()).isFalse();
        assertThat(query.page()).isZero();
        assertThat(query.size()).isEqualTo(NotificationQuery.DEFAULT_SIZE);
    }
}
