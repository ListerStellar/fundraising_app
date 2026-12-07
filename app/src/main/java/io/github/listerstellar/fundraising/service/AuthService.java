package io.github.listerstellar.fundraising.service;

import io.github.listerstellar.fundraising.dto.AuthResponseDto;
import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.dto.LoginRequestDto;
import io.github.listerstellar.fundraising.dto.RegisterRequestDto;

/**
 * Service interface for user registration, authentication, and current session profile retrieval.
 */
public interface AuthService {

    /**
     * Registers a new standard user account and returns an issued JWT access token.
     *
     * @param registerRequestDto registration payload containing unique username, email, and password
     * @return authentication response containing JWT token and created customer profile
     * @throws io.github.listerstellar.fundraising.exception.CustomerAlreadyExistsException if username or email is already taken
     */
    AuthResponseDto register(RegisterRequestDto registerRequestDto);

    /**
     * Authenticates a user by username or email and password, returning a JWT access token.
     *
     * @param loginRequestDto login credentials (username or email + password)
     * @return authentication response containing JWT token and customer profile
     * @throws org.springframework.security.authentication.BadCredentialsException if credentials are invalid
     */
    AuthResponseDto login(LoginRequestDto loginRequestDto);

    /**
     * Retrieves the profile of the currently authenticated customer.
     *
     * @return current customer's response DTO
     * @throws org.springframework.security.access.AccessDeniedException if no authenticated user is present
     * @throws io.github.listerstellar.fundraising.exception.EntityNotFoundException if the authenticated customer no longer exists
     */
    CustomerResponseDto getCurrentCustomer();
}
