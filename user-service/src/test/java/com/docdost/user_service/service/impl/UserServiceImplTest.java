package com.docdost.user_service.service.impl;

import com.docdost.user_service.dto.requests.EmailUpdateRequest;
import com.docdost.user_service.dto.requests.PasswordUpdateRequest;
import com.docdost.user_service.dto.requests.UsernameUpdateRequest;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.exceptions.types.EmailAlreadyUsedException;
import com.docdost.user_service.exceptions.types.IncorrectPasswordException;
import com.docdost.user_service.exceptions.types.UserNotFoundException;
import com.docdost.user_service.exceptions.types.UsernameAlreadyUsedException;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.service.UserEventService;
import com.docdost.user_service.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceImplTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final UserEventService userEvents = mock(UserEventService.class);
    private final UserServiceImpl service = new UserServiceImpl(repository, encoder, userEvents);
    private User alice;

    @BeforeEach
    void setUp() {
        alice = TestUsers.user("alice", "alice@example.com");
        when(repository.findById(alice.getUserId())).thenReturn(Optional.of(alice));
        when(repository.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches("right", alice.getPassword())).thenReturn(true);
        when(encoder.encode("new-password")).thenReturn("hashed-new");
    }

    @Test
    void summaryHasNoEmail() {
        assertThat(service.getSummary(alice.getUserId()).username()).isEqualTo("alice");
    }

    @Test
    void unknownUserIsNotFound() {
        assertThatThrownBy(() -> service.getUser(UUID.randomUUID())).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void lookupByEmailOrUsername() {
        when(repository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(repository.findByUsernameIgnoreCase("ALICE")).thenReturn(Optional.of(alice));

        assertThat(service.lookup(" Alice@Example.com").userId()).isEqualTo(alice.getUserId());
        assertThat(service.lookup("ALICE").userId()).isEqualTo(alice.getUserId());
        assertThatThrownBy(() -> service.lookup("ghost")).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void updateUsername() {
        assertThat(service.updateUsername(alice.getUserId(), new UsernameUpdateRequest("alice_2")).getUsername())
                .isEqualTo("alice_2");
        verify(userEvents).updated(alice);
    }

    @Test
    void unchangedUsernameOrEmailSavesNothingAndAnnouncesNothing() {
        service.updateUsername(alice.getUserId(), new UsernameUpdateRequest(" alice "));
        service.updateEmail(alice.getUserId(), new EmailUpdateRequest("Alice@Example.com", "right"));

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(userEvents);
    }

    @Test
    void updateUsernameToTakenNameFails() {
        when(repository.existsByUsernameIgnoreCase("bob")).thenReturn(true);

        assertThatThrownBy(() -> service.updateUsername(alice.getUserId(), new UsernameUpdateRequest("bob")))
                .isInstanceOf(UsernameAlreadyUsedException.class);
        verifyNoInteractions(userEvents);
    }

    @Test
    void changingOnlyTheCaseOfYourOwnUsernameIsAllowed() {
        when(repository.existsByUsernameIgnoreCase("Alice")).thenReturn(true);

        assertThat(service.updateUsername(alice.getUserId(), new UsernameUpdateRequest("Alice")).getUsername())
                .isEqualTo("Alice");
    }

    @Test
    void updateEmailRequiresCurrentPasswordAndNormalises() {
        assertThat(service.updateEmail(alice.getUserId(), new EmailUpdateRequest("New@Example.com", "right")).getEmail())
                .isEqualTo("new@example.com");

        assertThatThrownBy(() -> service.updateEmail(alice.getUserId(), new EmailUpdateRequest("x@example.com", "wrong")))
                .isInstanceOf(IncorrectPasswordException.class);
        verify(userEvents, times(1)).updated(alice);
    }

    @Test
    void updateEmailToTakenEmailFails() {
        when(repository.existsByEmail("bob@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.updateEmail(alice.getUserId(), new EmailUpdateRequest("bob@example.com", "right")))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void updatePasswordHashesAndRevokesRefreshTokens() {
        int before = alice.getTokenVersion();

        service.updatePassword(alice.getUserId(), new PasswordUpdateRequest("right", "new-password"));

        assertThat(alice.getPassword()).isEqualTo("hashed-new");
        assertThat(alice.getTokenVersion()).isEqualTo(before + 1);
        verifyNoInteractions(userEvents);
    }

    @Test
    void updatePasswordWithWrongOldPasswordChangesNothing() {
        String oldHash = alice.getPassword();

        assertThatThrownBy(() -> service.updatePassword(alice.getUserId(), new PasswordUpdateRequest("wrong", "new-password")))
                .isInstanceOf(IncorrectPasswordException.class);
        assertThat(alice.getPassword()).isEqualTo(oldHash);
        verify(repository, never()).saveAndFlush(any());
    }
}
