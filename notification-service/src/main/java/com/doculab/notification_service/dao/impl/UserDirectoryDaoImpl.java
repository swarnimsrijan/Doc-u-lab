package com.doculab.notification_service.dao.impl;

import com.doculab.notification_service.dao.UserDirectoryDao;
import com.doculab.notification_service.model.KnownUser;
import com.doculab.notification_service.repository.KnownUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class UserDirectoryDaoImpl implements UserDirectoryDao {

    private final KnownUserRepository repository;

    @Override
    public void save(UUID userId, String username, String email, Instant at) {
        repository.upsert(userId, username, email, at);
    }

    @Override
    public Optional<KnownUser> find(UUID userId) {
        return repository.findById(userId);
    }

    @Override
    public Map<UUID, String> usernames(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(userIds)).stream()
                .collect(Collectors.toUnmodifiableMap(KnownUser::getUserId, KnownUser::getUsername));
    }

    @Override
    public Map<String, UUID> resolveUsernames(Collection<String> usernames) {
        Set<String> wanted = usernames.stream().map(u -> u.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        if (wanted.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<UUID>> matches = repository.findByLowerUsernameIn(wanted).stream()
                .collect(Collectors.groupingBy(u -> u.getUsername().toLowerCase(Locale.ROOT),
                        Collectors.mapping(KnownUser::getUserId, Collectors.toSet())));
        return matches.entrySet().stream()
                .filter(e -> e.getValue().size() == 1)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> e.getValue().iterator().next()));
    }
}
