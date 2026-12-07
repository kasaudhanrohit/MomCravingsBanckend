package com.momcravings.api.user;

import com.momcravings.api.auth.AccountService;
import com.momcravings.api.auth.AuthDtos.ChangePasswordRequest;
import com.momcravings.api.auth.AuthDtos.UpdateProfileRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own account. The user id always comes from the token, never from the URL. */
@RestController
@RequestMapping("/api/v1/users/me")
public class ProfileController {

    private final AccountService accounts;

    public ProfileController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public UserDto get(@AuthenticationPrincipal Jwt jwt) {
        return UserDto.from(accounts.current(jwt.getSubject()));
    }

    @PutMapping
    public UserDto update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return UserDto.from(accounts.updateProfile(jwt.getSubject(), request));
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        accounts.changePassword(jwt.getSubject(), request);
    }

    @PostMapping("/addresses")
    public UserDto addAddress(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Address address) {
        return UserDto.from(accounts.saveAddress(jwt.getSubject(), null, address));
    }

    @PutMapping("/addresses/{addressId}")
    public UserDto updateAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable String addressId, @Valid @RequestBody Address address) {
        return UserDto.from(accounts.saveAddress(jwt.getSubject(), addressId, address));
    }

    @DeleteMapping("/addresses/{addressId}")
    public UserDto deleteAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable String addressId) {
        return UserDto.from(accounts.deleteAddress(jwt.getSubject(), addressId));
    }
}
