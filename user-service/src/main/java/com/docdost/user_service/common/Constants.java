package com.docdost.user_service.common;

public final class Constants {

    private Constants() {}

    // JWT
    public static final String JWT_HEADER = "Authorization";
    public static final String JWT_TOKEN_PREFIX = "Bearer ";
    public static final String JWT_CLAIM_EMAIL = "email";
    public static final String JWT_CLAIM_USERNAME = "username";
    public static final String JWT_CLAIM_ROLE = "role";
    public static final String JWT_CLAIM_TOKEN_TYPE = "type";
    public static final String JWT_CLAIM_TOKEN_VERSION = "ver";

    // Validation
    public static final int PASSWORD_MIN_LENGTH = 8;
    // BCrypt only uses the first 72 bytes, so cap the length well below that.
    public static final int PASSWORD_MAX_LENGTH = 64;
    public static final String USERNAME_REGEX = "^[A-Za-z0-9_]{3,25}$";

    // API paths
    public static final String API_BASE = "/api/v1";
    public static final String AUTH_BASE = API_BASE + "/auth";
    public static final String USER_BASE = API_BASE + "/users";
    public static final String ADMIN_USERS_BASE = API_BASE + "/admin/users";

    // Success messages
    public static final String SUCCESS_USER_REGISTER = "User registered successfully.";
    public static final String SUCCESS_USER_LOGIN = "User login successful.";
    public static final String SUCCESS_TOKEN_REFRESH = "Token refreshed successfully.";
    public static final String SUCCESS_USER_FETCHED = "User fetched successfully.";
    public static final String SUCCESS_USER_UPDATE = "User details updated successfully.";
    public static final String SUCCESS_PASSWORD_UPDATE = "Password updated. Sign in again on other devices.";
    public static final String SUCCESS_ROLE_UPDATE = "Role updated successfully.";
    public static final String SUCCESS_USER_BLOCKED = "User blocked.";
    public static final String SUCCESS_USER_UNBLOCKED = "User unblocked.";

    // Error messages
    public static final String ERROR_USER_ALREADY_EXISTS = "A user with this email already exists.";
    public static final String ERROR_USERNAME_TAKEN = "This username is already taken.";
    public static final String ERROR_INVALID_CREDENTIALS = "Invalid email/username or password.";
    public static final String ERROR_INVALID_USERNAME_FORMAT =
            "Username must be 3-25 characters: letters, digits or underscore.";
    public static final String ERROR_PASSWORD_LENGTH =
            "Password must be between " + PASSWORD_MIN_LENGTH + " and " + PASSWORD_MAX_LENGTH + " characters.";
    public static final String ERROR_USER_NOT_FOUND = "User not found.";
    public static final String ERROR_USER_BLOCKED = "This account is blocked.";
    public static final String ERROR_UNAUTHORIZED = "Authentication is required.";
    public static final String ERROR_FORBIDDEN = "You do not have access.";
    public static final String ERROR_INVALID_TOKEN = "Invalid or expired token.";
    public static final String ERROR_VALIDATION = "Request validation failed.";
    public static final String ERROR_MALFORMED_REQUEST = "Malformed request body.";
    public static final String ERROR_CONFLICT = "The request conflicts with existing data.";
    public static final String ERROR_SOMETHING_WENT_WRONG = "Something went wrong. Please try again later.";

    // Error codes
    public static final String EX_USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String EX_EMAIL_TAKEN = "EMAIL_ALREADY_USED";
    public static final String EX_USERNAME_TAKEN = "USERNAME_ALREADY_USED";
    public static final String EX_INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String EX_USER_BLOCKED = "USER_BLOCKED";
    public static final String EX_INVALID_TOKEN = "INVALID_TOKEN";
    public static final String EX_UNAUTHORIZED = "UNAUTHORIZED";
    public static final String EX_FORBIDDEN = "FORBIDDEN";
    public static final String EX_VALIDATION = "VALIDATION_FAILED";
    public static final String EX_BAD_REQUEST = "BAD_REQUEST";
    public static final String EX_CONFLICT = "CONFLICT";
    public static final String EX_INTERNAL_ERROR = "INTERNAL_SERVER_ERROR";
}
