package io.github.listerstellar.fundraising.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record FundraisingPatchRequestDto(
        @Pattern(regexp = ".*\\S.*", message = "Name can't be blank")
        @Size(max = 256, message = "Name must have between 1 and 256 characters")
        String name,
        @Min(value = 10, message = "Goal can't be less than 10 EUR")
        BigDecimal goal,
        @Size(max = 10000, message = "Description can't be longer than 10000 symbols")
        String description,
        UUID creatorId
) {}
