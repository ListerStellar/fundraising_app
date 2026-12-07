package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

@Schema(description = "Fundraising campaign details")
public record FundraisingResponseDto(
        @Schema(description = "Campaign UUID", example = "660e8400-e29b-41d4-a716-446655440001")
        UUID id,
        @Schema(description = "Campaign title", example = "Clean Water for All")
        String name,
        @Schema(description = "Target fundraising goal in EUR", example = "5000.00")
        BigDecimal goal,
        @Schema(description = "Detailed campaign description", example = "Raising funds to build clean water wells in rural communities.")
        String description,
        @Schema(description = "Creator customer UUID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID creatorId,
        @Schema(description = "Creator username", example = "jane_doe")
        String creatorUsername,
        @Schema(description = "UUIDs of customers who favourited this campaign")
        Set<UUID> favouriteCustomerIds
) {
}
