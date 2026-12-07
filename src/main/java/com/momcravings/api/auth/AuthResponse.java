package com.momcravings.api.auth;

import com.momcravings.api.user.UserDto;

/** expiresAt is epoch milliseconds, as the frontend's AuthResponse expects. */
public record AuthResponse(String accessToken, long expiresAt, UserDto user) {}
