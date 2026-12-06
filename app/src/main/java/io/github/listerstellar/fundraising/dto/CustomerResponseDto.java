package io.github.listerstellar.fundraising.dto;

import io.github.listerstellar.fundraising.entity.Role;

import java.util.Set;
import java.util.UUID;

public record CustomerResponseDto(
        UUID id,
        String username,
        String email,
        String firstName,
        String lastName,
        String phoneNumber,
        Role role,
        Set<UUID> favouriteFundraisingIds
) {
}
