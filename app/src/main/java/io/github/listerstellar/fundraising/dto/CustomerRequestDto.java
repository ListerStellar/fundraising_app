package io.github.listerstellar.fundraising.dto;

import io.github.listerstellar.fundraising.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequestDto(
        @NotBlank(message = "Username can't be blank")
        @Pattern(regexp = "^[^@\\s]+$", message = "Username cannot contain '@' or whitespace")
        @Size(max = 100, message = "Username can have maximum 100 symbols")
        String username,
        @NotBlank(message = "Email can't be blank")
        @Size(max = 254, message = "Email can have maximum 254 symbols")
        @Email(message = "Wrong email format")
        String email,
        @NotBlank(message = "Password can't be blank")
        @Size(min = 6, max = 100, message = "Password must have between 6 and 100 symbols")
        String password,
        @Size(min = 1, max = 100, message = "First name can have minimum 1 and maximum 100 symbols")
        String firstName,
        @Size(min = 1, max = 100, message = "Second name can have minimum 1 and maximum 100 symbols")
        String lastName,
        @Size(max = 20, message = "Phone number can have maximum 20 characters")
        @Pattern(regexp = "^\\+?[0-9]{3,20}$", message = "Phone number must contain between 3 and 20 digits")
        String phoneNumber,
        Role role
) {
}
