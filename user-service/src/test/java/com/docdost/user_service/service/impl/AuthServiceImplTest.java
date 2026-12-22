package com.docdost.user_service.service.impl;

import com.docdost.user_service.config.AdminProperties;
import com.docdost.user_service.dto.requests.LogInRequest;
import com.docdost.user_service.dto.requests.RegisterRequest;
import com.docdost.user_service.dto.responses.AuthResponse;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.exceptions.types.EmailAlreadyUsedException;
import com.docdost.user_service.exceptions.types.InvalidCredentialsException;
import com.docdost.user_service.exceptions.types.InvalidTokenException;
import com.docdost.user_service.exceptions.types.UserBlockedException;
import com.docdost.user_service.exceptions.types.UsernameAlreadyUsedException;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.security.JwtClaims;
import com.docdost.user_service.service.JwtService;
import com.docdost.user_service.service.UserEventService;
import com.docdost.user_service.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthServiceImplTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtService jwt = mock(JwtService.class);
    private final UserEventService userEvents = mock(UserEventService.class);
    private AuthServiceImpl auth;

    @BeforeEach
    void setUp() {
        when(encoder.encode(anyString())).thenAnswer(i -> "hashed:" + i.getArgument(0));
        when(jwt.generateAccessToken(any())).thenReturn("access");
        when(jwt.generateRefreshToken(any())).thenReturn("refresh");
        when(jwt.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));
        when(repository.saveAndFlush(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            User saved = TestUsers.user(u.getUsername(), u.getEmail());
            saved.setPassword(u.getPassword());
            return saved;
        });
        auth = new AuthServiceImpl(repository, encoder, jwt, new AdminProperties(List.of(" Root@Example.com ")), userEvents);
    }

    @Test
    void registerNormalisesEmailHashesPasswordAndReturnsTokens() {
        AuthResponse response = auth.register(new RegisterRequest("  Alice@Example.COM ", "Alice_1", "s3cret-pass"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(saved.getValue().getUsername()).isEqualTo("Alice_1");
        assertThat(saved.getValue().getPassword()).isEqualTo("hashed:s3cret-pass");
        assertThat(saved.getValue().getRole()).isEqualTo(GlobalUserRoles.USER);

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getRefreshToken()).isEqualTo("refresh");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(900);
        assertThat(response.getUser().getEmail()).isEqualTo("alice@example.com");
        // Announced with the saved user, which has its id.
        verify(userEvents).registered(argThat(u -> u.getUserId() != null && u.getEmail().equals("alice@example.com")));
    }

    @Test
    void registerWithBootstrapAdminEmailGetsAdminRole() {
        auth.register(new RegisterRequest("root@example.com", "root", "s3cret-pass"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(GlobalUserRoles.ADMIN);
    }

    @Test
    void registerRejectsTakenEmail() {
        when(repository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> auth.register(new RegisterRequest("alice@example.com", "alice", "s3cret-pass")))
                .isInstanceOf(EmailAlreadyUsedException.class);
        verifyNoInteractions(userEvents);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void registerRejectsTakenUsernameIgnoringCase() {
        when(repository.existsByUsernameIgnoreCase("ALICE")).thenReturn(true);

        assertThatThrownBy(() -> auth.register(new RegisterRequest("new@example.com", "ALICE", "s3cret-pass")))
                .isInstanceOf(UsernameAlreadyUsedException.class);
        verifyNoInteractions(userEvents);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void loginByEmailIsCaseInsensitive() {
        User user = TestUsers.user("alice", "alice@example.com");
        when(repository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(encoder.matches("pw", user.getPassword())).thenReturn(true);

        AuthResponse response = auth.login(new LogInRequest("ALICE@example.com", "pw"));

        assertThat(response.getUser().getUserId()).isEqualTo(user.getUserId());
    }

    @Test
    void loginByUsername() {
        User user = TestUsers.user("alice", "alice@example.com");
        when(repository.findByUsernameIgnoreCase("Alice")).thenReturn(Optional.of(user));
        when(encoder.matches("pw", user.getPassword())).thenReturn(true);

        assertThat(auth.login(new LogInRequest("Alice", "pw")).getAccessToken()).isEqualTo("access");
    }

    @Test
    void loginWithWrongPasswordFails() {
        User user = TestUsers.user("alice", "alice@example.com");
        when(repository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", user.getPassword())).thenReturn(false);

        assertThatThrownBy(() -> auth.login(new LogInRequest("alice", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(jwt, never()).generateAccessToken(any());
    }

    @Test
    void loginForUnknownUserFailsTheSameWayAndStillChecksAHash() {
        when(repository.findByUsernameIgnoreCase("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auth.login(new LogInRequest("ghost", "pw")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(encoder).matches(eq("pw"), anyString());
    }

    @Test
    void blockedUserCannotLogIn() {
        User user = TestUsers.user("alice", "alice@example.com");
        user.setBlocked(true);
        when(repository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));
        when(encoder.matches("pw", user.getPassword())).thenReturn(true);

        assertThatThrownBy(() -> auth.login(new LogInRequest("alice", "pw")))
                .isInstanceOf(UserBlockedException.class);
    }

    @Test
    void blockedUserIsOnlyRevealedAfterTheCorrectPassword() {
        User user = TestUsers.user("alice", "alice@example.com");
        user.setBlocked(true);
        when(repository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", user.getPassword())).thenReturn(false);

        assertThatThrownBy(() -> auth.login(new LogInRequest("alice", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refreshIssuesNewTokensWhenVersionMatches() {
        User user = TestUsers.user("alice", "alice@example.com");
        user.setTokenVersion(2);
        when(jwt.parse("r", TokenType.REFRESH)).thenReturn(claims(user, 2));
        when(repository.findById(user.getUserId())).thenReturn(Optional.of(user));

        assertThat(auth.refreshToken("r").getRefreshToken()).isEqualTo("refresh");
    }

    @Test
    void refreshWithRevokedVersionFails() {
        User user = TestUsers.user("alice", "alice@example.com");
        user.setTokenVersion(3);
        when(jwt.parse("r", TokenType.REFRESH)).thenReturn(claims(user, 2));
        when(repository.findById(user.getUserId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> auth.refreshToken("r")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void refreshForDeletedUserFails() {
        User user = TestUsers.user("alice", "alice@example.com");
        when(jwt.parse("r", TokenType.REFRESH)).thenReturn(claims(user, 0));
        when(repository.findById(user.getUserId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auth.refreshToken("r")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void refreshForBlockedUserFails() {
        User user = TestUsers.user("alice", "alice@example.com");
        user.setBlocked(true);
        when(jwt.parse("r", TokenType.REFRESH)).thenReturn(claims(user, 0));
        when(repository.findById(user.getUserId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> auth.refreshToken("r")).isInstanceOf(UserBlockedException.class);
    }

    @Test
    void usernameAvailability() {
        when(repository.existsByUsernameIgnoreCase("taken")).thenReturn(true);

        assertThat(auth.checkUsernameAvailability("taken").isAvailable()).isFalse();
        assertThat(auth.checkUsernameAvailability(" free ").isAvailable()).isTrue();
        assertThat(auth.checkUsernameAvailability(" free ").getUsername()).isEqualTo("free");
    }

    private static JwtClaims claims(User user, int version) {
        return new JwtClaims(user.getUserId(), null, null, user.getRole(), TokenType.REFRESH, version);
    }
}
