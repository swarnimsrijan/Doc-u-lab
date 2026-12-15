package com.docdost.user_service.service;

import com.docdost.user_service.entity.User;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.security.JwtClaims;

import java.time.Duration;

public interface JwtService {
    String generateAccessToken(User user);
    String generateRefreshToken(User user);

    /**
     * Verifies the signature, issuer, expiry and token type.
     *
     * @throws com.docdost.user_service.exceptions.types.InvalidTokenException if any check fails
     */
    JwtClaims parse(String token, TokenType expectedType);

    Duration accessTokenTtl();
}
