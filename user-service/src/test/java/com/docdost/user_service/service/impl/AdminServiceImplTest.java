package com.docdost.user_service.service.impl;

import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.exceptions.types.SelfModificationException;
import com.docdost.user_service.exceptions.types.UserNotFoundException;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.service.UserEventService;
import com.docdost.user_service.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminServiceImplTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final UserEventService events = mock(UserEventService.class);
    private final AdminServiceImpl service = new AdminServiceImpl(repository, events);
    private final UUID adminId = UUID.randomUUID();
    private User target;

    @BeforeEach
    void setUp() {
        target = TestUsers.user("bob", "bob@example.com");
        when(repository.findById(target.getUserId())).thenReturn(Optional.of(target));
        when(repository.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void updateRoleReportsOldAndNew() {
        var response = service.updateRole(adminId, target.getUserId(), GlobalUserRoles.ADMIN);

        assertThat(response.getOldRole()).isEqualTo(GlobalUserRoles.USER);
        assertThat(response.getNewRole()).isEqualTo(GlobalUserRoles.ADMIN);
        assertThat(target.getRole()).isEqualTo(GlobalUserRoles.ADMIN);
        verify(events).roleUpdated(target, GlobalUserRoles.USER, adminId);
    }

    @Test
    void settingTheSameRoleChangesNothingAndAnnouncesNothing() {
        var response = service.updateRole(adminId, target.getUserId(), GlobalUserRoles.USER);

        assertThat(response.getNewRole()).isEqualTo(GlobalUserRoles.USER);
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    void adminCannotDemoteThemselves() {
        assertThatThrownBy(() -> service.updateRole(adminId, adminId, GlobalUserRoles.USER))
                .isInstanceOf(SelfModificationException.class);
    }

    @Test
    void blockRevokesRefreshTokensOnce() {
        service.block(adminId, target.getUserId());
        service.block(adminId, target.getUserId());

        assertThat(target.isBlocked()).isTrue();
        assertThat(target.getTokenVersion()).isEqualTo(1);
        verify(repository, times(1)).saveAndFlush(target);
        verify(events, times(1)).blocked(target, adminId);
    }

    @Test
    void adminCannotBlockThemselves() {
        assertThatThrownBy(() -> service.block(adminId, adminId)).isInstanceOf(SelfModificationException.class);
    }

    @Test
    void unblock() {
        target.setBlocked(true);

        assertThat(service.unblock(adminId, target.getUserId()).blocked()).isFalse();
        verify(events).unblocked(target, adminId);
    }

    @Test
    void unblockingAnAccountThatIsNotBlockedAnnouncesNothing() {
        service.unblock(adminId, target.getUserId());

        verifyNoInteractions(events);
    }

    @Test
    void unknownTargetIsNotFound() {
        assertThatThrownBy(() -> service.block(adminId, UUID.randomUUID())).isInstanceOf(UserNotFoundException.class);
    }
}
