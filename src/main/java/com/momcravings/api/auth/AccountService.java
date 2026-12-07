package com.momcravings.api.auth;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.momcravings.api.auth.AuthDtos.ChangePasswordRequest;
import com.momcravings.api.auth.AuthDtos.LoginRequest;
import com.momcravings.api.auth.AuthDtos.RegisterRequest;
import com.momcravings.api.auth.AuthDtos.UpdateProfileRequest;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import com.momcravings.api.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-in, registration and the signed-in user's own profile and addresses. */
@Service
@Transactional
public class AccountService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Clock clock;
    /** Compared against when the email is unknown, so response time doesn't reveal registered emails. */
    private final String dummyHash;

    public AccountService(UserRepository users, PasswordEncoder encoder, TokenService tokens, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    public static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmail(normaliseEmail(request.email())).orElse(null);
        boolean matches = encoder.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Login failed", "Invalid email or password.");
        }
        requireActive(user);
        return tokens.issue(user);
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normaliseEmail(request.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("Registration failed", "An account with this email already exists.", "email", "Already registered");
        }
        if (users.existsByMobile(request.mobile())) {
            throw ApiException.conflict("Registration failed", "An account with this mobile number already exists.", "mobile", "Already registered");
        }
        User user = new User(Ids.newId("u-"), request.fullName().trim(), email, request.mobile(),
                encoder.encode(request.password()), User.Role.CUSTOMER, clock.instant());
        return tokens.issue(users.save(user));
    }

    /** The signed-in user. Blocked accounts are refused even while their token is still valid. */
    @Transactional(readOnly = true)
    public User current(String userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Please sign in again."));
        requireActive(user);
        return user;
    }

    public User updateProfile(String userId, UpdateProfileRequest request) {
        User user = current(userId);
        if (users.existsByMobileAndIdNot(request.mobile(), userId)) {
            throw ApiException.conflict("Update failed", "This mobile number is used by another account.", "mobile", "Already in use");
        }
        user.setFullName(request.fullName().trim());
        user.setMobile(request.mobile());
        return user;
    }

    public void changePassword(String userId, ChangePasswordRequest request) {
        User user = current(userId);
        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password not changed", "Current password is incorrect.",
                    java.util.Map.of("currentPassword", "Incorrect"));
        }
        user.setPasswordHash(encoder.encode(request.newPassword()));
    }

    /** Adds the address (no id) or replaces the one with the same id. The first address is always the default. */
    public User saveAddress(String userId, String addressId, Address address) {
        User user = current(userId);
        List<Address> list = new ArrayList<>(user.getAddresses());
        Address saved;
        if (addressId == null) {
            if (list.size() >= 10) {
                throw ApiException.badRequest("Too many addresses", "You can save up to 10 addresses.");
            }
            saved = address.withId(Ids.newId("a-"));
            list.add(saved);
        } else {
            int index = indexOf(list, addressId);
            saved = address.withId(addressId);
            list.set(index, saved);
        }
        if (saved.isDefault() || list.size() == 1) {
            list.replaceAll(a -> a.withDefault(a.id().equals(saved.id())));
        }
        ensureOneDefault(list);
        user.setAddresses(list);
        return user;
    }

    public User deleteAddress(String userId, String addressId) {
        User user = current(userId);
        List<Address> list = new ArrayList<>(user.getAddresses());
        list.remove(indexOf(list, addressId));
        ensureOneDefault(list);
        user.setAddresses(list);
        return user;
    }

    private static int indexOf(List<Address> list, String addressId) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(addressId)) {
                return i;
            }
        }
        throw ApiException.notFound("Address");
    }

    private static void ensureOneDefault(List<Address> list) {
        if (!list.isEmpty() && list.stream().noneMatch(Address::isDefault)) {
            list.set(0, list.get(0).withDefault(true));
        }
    }

    private static void requireActive(User user) {
        if (user.getStatus() == User.Status.BLOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Account blocked", "Your account has been blocked. Please contact support.");
        }
    }
}
