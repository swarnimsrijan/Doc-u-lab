package com.docdost.user_service.dto.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmailUpdateRequest {
    @NotBlank
    @Email
    @Size(max = 255)
    private String newEmail;

    /** Re-authentication: a stolen access token alone can't take over the account. */
    @NotBlank
    @ToString.Exclude
    private String currentPassword;
}
