package com.momcravings.api.auth;

import com.momcravings.api.auth.AuthDtos.ForgotPasswordRequest;
import com.momcravings.api.auth.AuthDtos.LoginRequest;
import com.momcravings.api.auth.AuthDtos.MessageResponse;
import com.momcravings.api.auth.AuthDtos.OtpChallenge;
import com.momcravings.api.auth.AuthDtos.RegisterRequest;
import com.momcravings.api.auth.AuthDtos.VerifyOtpRequest;
import com.momcravings.api.user.UserDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AccountService accounts;
    private final RegistrationService registration;

    public AuthController(AccountService accounts, RegistrationService registration) {
        this.accounts = accounts;
        this.registration = registration;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return accounts.login(request);
    }

    /**
     * Registration step 1: validates the details (409 if the email or mobile is taken) and emails a
     * 6-digit code. No account exists yet. 429 if a code was sent to this email less than a minute ago.
     */
    @PostMapping("/register/request-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OtpChallenge requestRegistrationOtp(@Valid @RequestBody RegisterRequest request) {
        return registration.requestCode(request);
    }

    /**
     * Registration step 2: creates the account when the code is right. A wrong code gives 400 with
     * {@code attemptsLeft}; the third wrong code, or an expired one, gives 410 and the signup starts over.
     * No token is issued: the customer signs in afterwards.
     */
    @PostMapping("/register/verify-otp")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto verifyRegistrationOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return UserDto.from(registration.verify(request));
    }

    /**
     * Always answers the same way so it can't be used to find out which emails are registered.
     * Sending the reset email is not implemented yet.
     */
    @PostMapping("/forgot-password")
    public MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return new MessageResponse("If an account exists for " + request.email().trim()
                + ", a reset link has been sent to it.");
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        return UserDto.from(accounts.current(jwt.getSubject()));
    }

    /** Tokens are stateless; the client discards its token. Kept so the documented endpoint exists. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
    }
}
