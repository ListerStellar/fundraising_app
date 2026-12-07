package io.github.listerstellar.fundraising.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Credentials for logging in with username or email")
public record LoginRequestDto(
        @Schema(description = "Username or email address", example = "jane_doe")
        @NotBlank(message = "Login can't be blank")
        String login,
        @Schema(description = "Account password", example = "secret123", format = "password")
        @NotBlank(message = "Password can't be blank")
        String password
) {
}
