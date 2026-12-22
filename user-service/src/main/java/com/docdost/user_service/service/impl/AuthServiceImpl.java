package com.docdost.user_service.service.impl;

import com.docdost.user_service.config.AdminProperties;
import com.docdost.user_service.dto.requests.LogInRequest;
import com.docdost.user_service.dto.requests.RegisterRequest;
import com.docdost.user_service.dto.responses.AuthResponse;
import com.docdost.user_service.dto.responses.UserAvailabilityResponse;
import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.GlobalUserRoles;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.exceptions.types.EmailAlreadyUsedException;
import com.docdost.user_service.exceptions.types.InvalidCredentialsException;
import com.docdost.user_service.exceptions.types.InvalidTokenException;
import com.docdost.user_service.exceptions.types.UserBlockedException;
import com.docdost.user_service.exceptions.types.UsernameAlreadyUsedException;
import com.docdost.user_service.mapper.UserMapper;
import com.docdost.user_service.repository.UserRepository;
import com.docdost.user_service.security.JwtClaims;
import com.docdost.user_service.service.AuthService;
import com.docdost.user_service.service.JwtService;
import com.docdost.user_service.service.UserEventService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AdminProperties adminProperties;
    private final UserEventService userEvents;
    /** Compared against when the user doesn't exist, so both paths cost one BCrypt check. */
    private final String dummyHash;

    public AuthServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                           AdminProperties adminProperties, UserEventService userEvents) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.adminProperties = adminProperties;
        this.userEvents = userEvents;
        this.dummyHash = passwordEncoder.encode("doculab-timing-equaliser");
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normaliseEmail(request.getEmail());
        String username = request.getUsername().trim();

        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new UsernameAlreadyUsedException();
        }

        User user = new User();
        user.setEmail(email);
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(adminProperties.isAdminEmail(email) ? GlobalUserRoles.ADMIN : GlobalUserRoles.USER);
        user = userRepository.saveAndFlush(user);
        userEvents.registered(user);

        log.info("User registered: {}", user.getUserId());
        return tokensFor(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LogInRequest request) {
        String identifier = request.getIdentifier().trim();
        Optional<User> found = identifier.contains("@")
                ? userRepository.findByEmail(normaliseEmail(identifier))
                : userRepository.findByUsernameIgnoreCase(identifier);

        if (found.isEmpty()) {
            passwordEncoder.matches(request.getPassword(), dummyHash);
            throw new InvalidCredentialsException();
        }
        User user = found.get();
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException();
        }
        if (user.isBlocked()) {
            throw new UserBlockedException();
        }
        log.info("User logged in: {}", user.getUserId());
        return tokensFor(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse refreshToken(String refreshToken) {
        JwtClaims claims = jwtService.parse(refreshToken, TokenType.REFRESH);
        User user = userRepository.findById(claims.userId()).orElseThrow(InvalidTokenException::new);
        if (claims.tokenVersion() != user.getTokenVersion()) {
            throw new InvalidTokenException();
        }
        if (user.isBlocked()) {
            throw new UserBlockedException();
        }
        return tokensFor(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserAvailabilityResponse checkUsernameAvailability(String username) {
        String trimmed = username.trim();
        return new UserAvailabilityResponse(trimmed, !userRepository.existsByUsernameIgnoreCase(trimmed));
    }

    private AuthResponse tokensFor(User user) {
        return new AuthResponse(
                jwtService.generateAccessToken(user),
                jwtService.generateRefreshToken(user),
                TOKEN_TYPE,
                jwtService.accessTokenTtl().toSeconds(),
                UserMapper.toResponse(user));
    }

    static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
