package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Payload for creating or fully updating a donation")
public record DonationRequestDto(
        @Schema(description = "Donation amount in EUR (minimum 1)", example = "50.00")
        @NotNull
        @Min(value = 1, message = "Amount must be >= 1 EUR")
        BigDecimal amount,
        @Schema(description = "Optional note accompanying the donation", example = "Keep up the great work!")
        @Size(max = 1000, message = "Description can have maximum 1000 symbols")
        String description,
        @Schema(description = "Donor customer UUID (defaults to authenticated user if omitted)", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID customerId,
        @Schema(description = "Target fundraising campaign UUID", example = "660e8400-e29b-41d4-a716-446655440001")
        @NotNull(message = "Donation must belong to the fundraising")
        UUID fundraisingId
) {
}
