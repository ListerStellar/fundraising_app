package io.github.listerstellar.fundraising.dto;

import io.github.listerstellar.fundraising.entity.Role;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Set;
import java.util.UUID;

@Schema(description = "Customer profile details")
public record CustomerResponseDto(
        @Schema(description = "Customer UUID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,
        @Schema(description = "Unique username", example = "jane_doe")
        String username,
        @Schema(description = "Email address", example = "jane.doe@example.com")
        String email,
        @Schema(description = "First name", example = "Jane")
        String firstName,
        @Schema(description = "Last name", example = "Doe")
        String lastName,
        @Schema(description = "Contact phone number", example = "+420123456789")
        String phoneNumber,
        @Schema(description = "Assigned role", example = "USER")
        Role role,
        @Schema(description = "UUIDs of fundraising campaigns favourited by this customer")
        Set<UUID> favouriteFundraisingIds
) {
}
