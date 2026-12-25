package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.responses.AdminUserResponse;
import com.docdost.user_service.dto.responses.PageResponse;
import com.docdost.user_service.dto.responses.RoleUpdateResponse;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.exceptions.types.SelfModificationException;
import com.docdost.user_service.exceptions.types.UserNotFoundException;
import com.docdost.user_service.mapper.UserMapper;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.service.AdminService;
import com.docdost.user_service.service.UserEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private final UserRepository userRepository;
    private final UserEventService userEvents;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> listUsers(Pageable pageable) {
        return PageResponse.of(userRepository.findAll(pageable).map(UserMapper::toAdmin));
    }

    @Override
    @Transactional
    public RoleUpdateResponse updateRole(UUID actorId, UUID targetId, GlobalUserRoles newRole) {
        if (actorId.equals(targetId) && newRole != GlobalUserRoles.ADMIN) {
            throw new SelfModificationException();
        }
        User user = load(targetId);
        GlobalUserRoles oldRole = user.getRole();
        if (oldRole != newRole) {
            user.setRole(newRole);
            user = userRepository.saveAndFlush(user);
            userEvents.roleUpdated(user, oldRole, actorId);
        }
        log.info("Role of user {} changed from {} to {} by {}", targetId, oldRole, newRole, actorId);
        return new RoleUpdateResponse(targetId, oldRole, newRole, user.getUpdatedAt());
    }

    @Override
    @Transactional
    public AdminUserResponse block(UUID actorId, UUID targetId) {
        if (actorId.equals(targetId)) {
            throw new SelfModificationException();
        }
        User user = load(targetId);
        if (!user.isBlocked()) {
            user.setBlocked(true);
            user.setTokenVersion(user.getTokenVersion() + 1);
            user = userRepository.saveAndFlush(user);
            userEvents.blocked(user, actorId);
            log.info("User {} blocked by {}", targetId, actorId);
        }
        return UserMapper.toAdmin(user);
    }

    @Override
    @Transactional
    public AdminUserResponse unblock(UUID actorId, UUID targetId) {
        User user = load(targetId);
        if (user.isBlocked()) {
            user.setBlocked(false);
            user = userRepository.saveAndFlush(user);
            userEvents.unblocked(user, actorId);
            log.info("User {} unblocked by {}", targetId, actorId);
        }
        return UserMapper.toAdmin(user);
    }

    private User load(UUID userId) {
        return userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
    }
}
