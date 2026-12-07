package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Ranked top donor summary for a fundraising campaign")
public record TopDonorDto(
        @Schema(description = "Donor customer UUID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID customerId,
        @Schema(description = "Donor username", example = "jane_doe")
        String username,
        @Schema(description = "Donor first name", example = "Jane")
        String firstName,
        @Schema(description = "Donor last name", example = "Doe")
        String lastName,
        @Schema(description = "Total amount donated to the campaign in EUR", example = "250.00")
        BigDecimal totalDonated
) {
}

