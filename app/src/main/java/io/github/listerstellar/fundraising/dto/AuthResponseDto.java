package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Authentication response containing JWT access token and user profile")
public record AuthResponseDto(
        @Schema(description = "JWT bearer access token", example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...")
        String accessToken,
        @Schema(description = "Token type scheme", example = "Bearer")
        String tokenType,
        @Schema(description = "Token expiration time in seconds", example = "86400")
        long expiresIn,
        @Schema(description = "Authenticated customer profile")
        CustomerResponseDto customer
) {
}
