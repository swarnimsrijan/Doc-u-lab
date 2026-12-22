package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.events.UserRegisteredEvent;
import com.docdost.user_service.dto.events.UserUpdatedEvent;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.service.UserEventService;
import com.doculab.events.DomainEvent;
import com.doculab.events.EventPublisher;
import com.doculab.events.EventTypes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Builds the payloads and hands them to the outbox. Every event is keyed, and acted, by the user. */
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

    private void publish(String topic, User user, Object data) {
        events.publish(DomainEvent.builder().topic(topic).key(user.getUserId()).actorId(user.getUserId()).data(data).build());
    }
}
