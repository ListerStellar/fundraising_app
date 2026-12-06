package io.github.listerstellar.fundraising.dto;

public record AuthResponseDto(
        String accessToken,
        String tokenType,
        long expiresIn,
        CustomerResponseDto customer
) {
}
