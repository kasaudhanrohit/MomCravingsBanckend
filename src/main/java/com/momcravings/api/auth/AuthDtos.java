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

    /** Step 2 of registration: the 6-digit code sent in step 1 (POST /auth/register/request-otp). */
    public record VerifyOtpRequest(
            @NotBlank @Size(max = 40) String verificationId,
            @NotBlank @Pattern(regexp = "^\\d{6}$", message = "must be the 6-digit code") String code) {}

    /**
     * Answer to step 1. expiresAt is epoch milliseconds; a new code can be requested after resendAfterSeconds.
     * channel is EMAIL for now (SMS later); destination is where the code was sent.
     */
    public record OtpChallenge(String verificationId, String channel, String destination, long expiresAt,
                               int attemptsLeft, int resendAfterSeconds) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Pattern(regexp = Patterns.MOBILE, message = "must be a valid 10-digit mobile number") String mobile) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record MessageResponse(String message) {}
}
