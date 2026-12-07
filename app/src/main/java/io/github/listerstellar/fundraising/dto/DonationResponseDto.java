package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Donation details")
public record DonationResponseDto(
        @Schema(description = "Donation UUID", example = "770e8400-e29b-41d4-a716-446655440002")
        UUID id,
        @Schema(description = "Donation amount in EUR", example = "50.00")
        BigDecimal amount,
        @Schema(description = "Timestamp when the donation was made (UTC)", example = "2026-01-15T12:30:00Z")
        Instant donationDate,
        @Schema(description = "Optional note accompanying the donation", example = "Keep up the great work!")
        String description,
        @Schema(description = "Donor customer UUID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID customerId,
        @Schema(description = "Donor username", example = "jane_doe")
        String customerUsername,
        @Schema(description = "Target fundraising campaign UUID", example = "660e8400-e29b-41d4-a716-446655440001")
        UUID fundraisingId
) {
}
