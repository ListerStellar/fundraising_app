package io.github.listerstellar.fundraising.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequestDto(
        @NotBlank(message = "Login can't be blank")
        String login,
        @NotBlank(message = "Password can't be blank")
        String password
) {
}
