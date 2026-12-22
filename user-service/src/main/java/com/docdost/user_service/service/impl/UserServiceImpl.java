package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.requests.EmailUpdateRequest;
import com.docdost.user_service.dto.requests.PasswordUpdateRequest;
import com.docdost.user_service.dto.requests.UsernameUpdateRequest;
import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.dto.responses.UserSummaryResponse;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.exceptions.types.EmailAlreadyUsedException;
import com.docdost.user_service.exceptions.types.IncorrectPasswordException;
import com.docdost.user_service.exceptions.types.UserNotFoundException;
import com.docdost.user_service.exceptions.types.UsernameAlreadyUsedException;
import com.docdost.user_service.mapper.UserMapper;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.service.UserEventService;
import com.docdost.user_service.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserEventService userEvents;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId) {
        return UserMapper.toResponse(load(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummaryResponse getSummary(UUID userId) {
        return UserMapper.toSummary(load(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummaryResponse lookup(String identifier) {
        String trimmed = identifier.trim();
        return (trimmed.contains("@")
                ? userRepository.findByEmail(AuthServiceImpl.normaliseEmail(trimmed))
                : userRepository.findByUsernameIgnoreCase(trimmed))
                .map(UserMapper::toSummary)
                .orElseThrow(UserNotFoundException::new);
    }

    @Override
    @Transactional
    public UserResponse updateUsername(UUID userId, UsernameUpdateRequest request) {
        User user = load(userId);
        String username = request.getNewUsername().trim();
        // Changing only the case of your own username is allowed.
        if (!username.equalsIgnoreCase(user.getUsername()) && userRepository.existsByUsernameIgnoreCase(username)) {
            throw new UsernameAlreadyUsedException();
        }
        if (username.equals(user.getUsername())) {
            return UserMapper.toResponse(user);
        }
        user.setUsername(username);
        user = userRepository.saveAndFlush(user);
        userEvents.updated(user);
        log.info("Username updated for user {}", userId);
        return UserMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateEmail(UUID userId, EmailUpdateRequest request) {
        User user = load(userId);
        requirePassword(user, request.getCurrentPassword());
        String email = AuthServiceImpl.normaliseEmail(request.getNewEmail());
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }
        if (email.equals(user.getEmail())) {
            return UserMapper.toResponse(user);
        }
        user.setEmail(email);
        user = userRepository.saveAndFlush(user);
        userEvents.updated(user);
        log.info("Email updated for user {}", userId);
        return UserMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updatePassword(UUID userId, PasswordUpdateRequest request) {
        User user = load(userId);
        requirePassword(user, request.getOldPassword());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        log.info("Password updated for user {}", userId);
        return UserMapper.toResponse(userRepository.saveAndFlush(user));
    }

    private void requirePassword(User user, String rawPassword) {
        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw new IncorrectPasswordException();
        }
    }

    private User load(UUID userId) {
        return userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
    }
}
