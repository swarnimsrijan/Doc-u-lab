package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.responses.UserResponse;
import com.docdost.user_service.exceptions.types.UserNotFoundException;
import com.docdost.user_service.mapper.UserMapper;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId) {
        return userRepository.findById(userId)
                .map(UserMapper::toResponse)
                .orElseThrow(UserNotFoundException::new);
    }
}
