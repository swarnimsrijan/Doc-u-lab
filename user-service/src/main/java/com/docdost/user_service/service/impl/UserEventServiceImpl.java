package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.events.UserAccessChangedEvent;
import com.docdost.user_service.dto.events.UserRegisteredEvent;
import com.docdost.user_service.dto.events.UserRoleUpdatedEvent;
import com.docdost.user_service.dto.events.UserUpdatedEvent;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.service.UserEventService;
import com.doculab.events.DomainEvent;
import com.doculab.events.EventPublisher;
import com.doculab.events.EventTypes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Builds the payloads and hands them to the outbox. Every event is keyed by the user; admin actions are acted by the admin. */
@Service
@RequiredArgsConstructor
public class UserEventServiceImpl implements UserEventService {

    private final EventPublisher events;

    @Override
    public void registered(User user) {
        publish(EventTypes.USER_REGISTERED, user, UserRegisteredEvent.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .build());
    }

    @Override
    public void updated(User user) {
        publish(EventTypes.USER_UPDATED, user, UserUpdatedEvent.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .build());
    }

    @Override
    public void blocked(User user, UUID adminId) {
        publish(EventTypes.USER_BLOCKED, user, adminId, accessChanged(user));
    }

    @Override
    public void unblocked(User user, UUID adminId) {
        publish(EventTypes.USER_UNBLOCKED, user, adminId, accessChanged(user));
    }

    @Override
    public void roleUpdated(User user, GlobalUserRoles oldRole, UUID adminId) {
        publish(EventTypes.USER_ROLE_UPDATED, user, adminId, UserRoleUpdatedEvent.builder()
                .userId(user.getUserId())
                .oldRole(oldRole)
                .newRole(user.getRole())
                .build());
    }

    private static UserAccessChangedEvent accessChanged(User user) {
        return UserAccessChangedEvent.builder().userId(user.getUserId()).build();
    }

    private void publish(String topic, User user, Object data) {
        publish(topic, user, user.getUserId(), data);
    }

    private void publish(String topic, User user, UUID actorId, Object data) {
        events.publish(DomainEvent.builder().topic(topic).key(user.getUserId()).actorId(actorId).data(data).build());
    }
}
