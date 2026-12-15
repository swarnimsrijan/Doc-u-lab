package com.docdost.user_service.security;

import com.docdost.user_service.common.Constants;
import com.docdost.user_service.enums.TokenType;
import com.docdost.user_service.exceptions.types.InvalidTokenException;
import com.docdost.user_service.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Authenticates requests carrying a valid access token. Requests with a missing or invalid token
 * continue unauthenticated, so protected endpoints answer 401 through the entry point.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(Constants.JWT_HEADER);
        if (header != null && header.startsWith(Constants.JWT_TOKEN_PREFIX)) {
            try {
                JwtClaims claims = jwtService.parse(header.substring(Constants.JWT_TOKEN_PREFIX.length()), TokenType.ACCESS);
                var principal = new AuthenticatedUser(claims.userId(), claims.username(), claims.role());
                var authentication = new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + claims.role().name())));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (InvalidTokenException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
