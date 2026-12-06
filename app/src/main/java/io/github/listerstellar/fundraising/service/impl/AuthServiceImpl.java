package io.github.listerstellar.fundraising.service.impl;

import io.github.listerstellar.fundraising.dto.AuthResponseDto;
import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.dto.LoginRequestDto;
import io.github.listerstellar.fundraising.dto.RegisterRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.exception.CustomerAlreadyExistsException;
import io.github.listerstellar.fundraising.mapper.CustomerMapper;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.security.JwtService;
import io.github.listerstellar.fundraising.service.AuthService;
import io.github.listerstellar.fundraising.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final CustomerService customerService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserProvider currentUserProvider;

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public AuthResponseDto register(RegisterRequestDto registerRequestDto) {
        String normalizedUsername = normalize(registerRequestDto.username());
        String normalizedEmail = normalize(registerRequestDto.email());

        if (customerRepository.existsByUsername(normalizedUsername)) {
            throw new CustomerAlreadyExistsException(normalizedUsername);
        }
        if (customerRepository.existsByEmail(normalizedEmail)) {
            throw new CustomerAlreadyExistsException(normalizedEmail);
        }

        String passwordHash = passwordEncoder.encode(registerRequestDto.password());
        Customer customer = customerMapper.toEntity(registerRequestDto, passwordHash);
        customer.setUsername(normalizedUsername);
        customer.setEmail(normalizedEmail);
        Customer saved = customerRepository.save(customer);
        String token = jwtService.generateToken(saved);

        return new AuthResponseDto(token, "Bearer", jwtService.getExpirationSeconds(), customerMapper.toDto(saved));
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponseDto login(LoginRequestDto loginRequestDto) {
        String identifier = normalize(loginRequestDto.login());
        Customer customer = customerRepository.findByUsernameOrEmail(identifier, identifier)
                .orElseThrow(() -> new BadCredentialsException("Invalid login or password"));

        if (!passwordEncoder.matches(loginRequestDto.password(), customer.getPasswordHash())) {
            throw new BadCredentialsException("Invalid login or password");
        }

        String token = jwtService.generateToken(customer);
        return new AuthResponseDto(token, "Bearer", jwtService.getExpirationSeconds(), customerMapper.toDto(customer));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponseDto getCurrentCustomer() {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        return customerService.getCustomerById(actor.id());
    }
}
