package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Payload for creating or fully updating a fundraising campaign")
public record FundraisingRequestDto(
        @Schema(description = "Campaign title", example = "Clean Water for All")
        @NotBlank(message = "Name can't be blank")
        @Size(max = 256, message = "Name must have between 1 and 256 characters")
        String name,
        @Schema(description = "Target fundraising goal in EUR (minimum 10)", example = "5000.00")
        @NotNull
        @Min(value = 10, message = "Goal can't be less than 10 EUR")
        BigDecimal goal,
        @Schema(description = "Detailed campaign description", example = "Raising funds to build clean water wells in rural communities.")
        @Size(max = 10000, message = "Description can't be longer than 10000 symbols")
        String description,
        @Schema(description = "Creator customer UUID (defaults to authenticated user if omitted)", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID creatorId
) {
}
