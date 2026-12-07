package com.momcravings.api.auth;

import com.momcravings.api.auth.AuthDtos.ForgotPasswordRequest;
import com.momcravings.api.auth.AuthDtos.LoginRequest;
import com.momcravings.api.auth.AuthDtos.MessageResponse;
import com.momcravings.api.auth.AuthDtos.RegisterRequest;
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

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return accounts.login(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return accounts.register(request);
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
