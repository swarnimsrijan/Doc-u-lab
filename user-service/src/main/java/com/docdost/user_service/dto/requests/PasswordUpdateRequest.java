package com.docdost.user_service.dto.requests;

import com.docdost.user_service.common.Constants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PasswordUpdateRequest {
    @NotBlank
    @ToString.Exclude
    private String oldPassword;

    @NotBlank
    @Size(min = Constants.PASSWORD_MIN_LENGTH, max = Constants.PASSWORD_MAX_LENGTH, message = Constants.ERROR_PASSWORD_LENGTH)
    @ToString.Exclude
    private String newPassword;
}
