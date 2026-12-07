package com.momcravings.api.auth;

import com.momcravings.api.common.Patterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request bodies for /auth and /users/me (frontend models in user.model.ts). */
public final class AuthDtos {

    private AuthDtos() {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank @Size(max = 72) String password) {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = Patterns.MOBILE, message = "must be a valid 10-digit mobile number") String mobile,
            // BCrypt only uses the first 72 bytes.
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Pattern(regexp = Patterns.MOBILE, message = "must be a valid 10-digit mobile number") String mobile) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record MessageResponse(String message) {}
}
