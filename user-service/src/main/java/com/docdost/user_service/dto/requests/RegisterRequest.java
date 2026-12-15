package com.docdost.user_service.dto.requests;

import com.docdost.user_service.common.Constants;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotBlank
    @Pattern(regexp = Constants.USERNAME_REGEX, message = Constants.ERROR_INVALID_USERNAME_FORMAT)
    private String username;

    @NotBlank
    @Size(min = Constants.PASSWORD_MIN_LENGTH, max = Constants.PASSWORD_MAX_LENGTH, message = Constants.ERROR_PASSWORD_LENGTH)
    @ToString.Exclude
    private String password;
}
