package io.github.listerstellar.fundraising.security;

import io.github.listerstellar.fundraising.entity.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String username,
        Role role
) {
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
