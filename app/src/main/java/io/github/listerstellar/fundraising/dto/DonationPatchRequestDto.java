package io.github.listerstellar.fundraising.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record DonationPatchRequestDto(
        @Min(value = 1, message = "Amount must be >= 1 EUR")
        BigDecimal amount,
        @Size(max = 1000, message = "Description can have maximum 1000 symbols")
        String description,
        UUID customerId,
        UUID fundraisingId
) {}
