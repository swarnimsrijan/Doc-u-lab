package com.docdost.user_service.dto.requests;

import com.docdost.user_service.common.Constants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsernameUpdateRequest {
    @NotBlank
    @Pattern(regexp = Constants.USERNAME_REGEX, message = Constants.ERROR_INVALID_USERNAME_FORMAT)
    private String newUsername;
}
