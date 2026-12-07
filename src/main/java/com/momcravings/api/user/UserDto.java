package com.momcravings.api.user;

import java.time.Instant;
import java.util.List;

/** Public view of a user (frontend model `User`); never contains the password hash. */
public record UserDto(
        String id,
        String fullName,
        String email,
        String mobile,
        User.Role role,
        User.Status status,
        String avatarUrl,
        List<Address> addresses,
        Instant createdAt) {

    public static UserDto from(User u) {
        return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getMobile(), u.getRole(), u.getStatus(),
                u.getAvatarUrl(), u.getAddresses(), u.getCreatedAt());
    }
}
