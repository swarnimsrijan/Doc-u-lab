package com.docdost.user_service.dto.responses;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuthResponse {
    @ToString.Exclude
    private String accessToken;
    @ToString.Exclude
    private String refreshToken;
    private String tokenType;
    /** Access token lifetime in seconds. */
    private long expiresIn;
    private UserResponse user;
}
