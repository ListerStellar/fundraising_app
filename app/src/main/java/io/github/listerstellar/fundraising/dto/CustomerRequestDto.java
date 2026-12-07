package io.github.listerstellar.fundraising.dto;

import io.github.listerstellar.fundraising.entity.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload for creating or fully updating a customer")
public record CustomerRequestDto(
        @Schema(description = "Unique username (no '@' or whitespace)", example = "jane_doe")
        @NotBlank(message = "Username can't be blank")
        @Pattern(regexp = "^[^@\\s]+$", message = "Username cannot contain '@' or whitespace")
        @Size(max = 100, message = "Username can have maximum 100 symbols")
        String username,
        @Schema(description = "Unique email address", example = "jane.doe@example.com")
        @NotBlank(message = "Email can't be blank")
        @Size(max = 254, message = "Email can have maximum 254 symbols")
        @Email(message = "Wrong email format")
        String email,
        @Schema(description = "Account password (6-100 characters)", example = "secret123", format = "password")
        @NotBlank(message = "Password can't be blank")
        @Size(min = 6, max = 100, message = "Password must have between 6 and 100 symbols")
        String password,
        @Schema(description = "First name", example = "Jane")
        @Size(min = 1, max = 100, message = "First name can have minimum 1 and maximum 100 symbols")
        String firstName,
        @Schema(description = "Last name", example = "Doe")
        @Size(min = 1, max = 100, message = "Second name can have minimum 1 and maximum 100 symbols")
        String lastName,
        @Schema(description = "Contact phone number (3-20 digits, optional leading '+')", example = "+420123456789")
        @Size(max = 20, message = "Phone number can have maximum 20 characters")
        @Pattern(regexp = "^\\+?[0-9]{3,20}$", message = "Phone number must contain between 3 and 20 digits")
        String phoneNumber,
        @Schema(description = "Customer role (admin-configurable, defaults to USER)", example = "USER")
        Role role
) {
}
