package io.github.listerstellar.fundraising.service.impl;

import io.github.listerstellar.fundraising.dto.CustomerPatchRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.exception.CustomerAlreadyExistsException;
import io.github.listerstellar.fundraising.exception.EntityNotFoundException;
import io.github.listerstellar.fundraising.mapper.CustomerMapper;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserProvider currentUserProvider;

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerResponseDto> getCustomers() {
        return customerRepository.findAll().stream()
                .map(customerMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Customer getCustomerEntityById(UUID customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Customer", customerId.toString()));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponseDto getCustomerById(UUID customerId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only view your own account");
        }
        return customerMapper.toDto(getCustomerEntityById(customerId));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponseDto getCustomerByUsername(String username) {
        String normalizedUsername = normalize(username);
        return customerMapper.toDto(
                customerRepository.getCustomerByUsername(normalizedUsername)
                        .orElseThrow(() -> new EntityNotFoundException("Customer", normalizedUsername))
        );
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponseDto getCustomerByEmail(String email) {
        String normalizedEmail = normalize(email);
        return customerMapper.toDto(
                customerRepository.getCustomerByEmail(normalizedEmail)
                        .orElseThrow(() -> new EntityNotFoundException("Customer", normalizedEmail))
        );
    }

    @Override
    public CustomerResponseDto createCustomer(CustomerRequestDto customerRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin()) {
            throw new AccessDeniedException("Only admins can directly create customer accounts");
        }

        String normalizedUsername = normalize(customerRequestDto.username());
        String normalizedEmail = normalize(customerRequestDto.email());

        if (customerRepository.existsByUsername(normalizedUsername)) {
            throw new CustomerAlreadyExistsException(normalizedUsername);
        }
        if (customerRepository.existsByEmail(normalizedEmail)) {
            throw new CustomerAlreadyExistsException(normalizedEmail);
        }

        String passwordHash = passwordEncoder.encode(customerRequestDto.password());
        Role role = customerRequestDto.role() != null ? customerRequestDto.role() : Role.USER;
        Customer customer = customerMapper.toEntity(customerRequestDto, passwordHash, role);
        customer.setUsername(normalizedUsername);
        customer.setEmail(normalizedEmail);
        return customerMapper.toDto(customerRepository.save(customer));
    }

    @Override
    public CustomerResponseDto updateCustomer(UUID customerId, CustomerRequestDto customerRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only modify your own account");
        }

        Customer customer = getCustomerEntityById(customerId);
        if (!actor.isAdmin() && customerRequestDto.role() != null && customerRequestDto.role() != customer.getRole()) {
            throw new AccessDeniedException("Only admins can change user roles");
        }

        String normalizedUsername = normalize(customerRequestDto.username());
        String normalizedEmail = normalize(customerRequestDto.email());

        if (!customer.getUsername().equals(normalizedUsername)
                && customerRepository.existsByUsername(normalizedUsername)) {
            throw new CustomerAlreadyExistsException(normalizedUsername);
        }
        if (!customer.getEmail().equals(normalizedEmail)
                && customerRepository.existsByEmail(normalizedEmail)) {
            throw new CustomerAlreadyExistsException(normalizedEmail);
        }

        customer.setUsername(normalizedUsername);
        customer.setEmail(normalizedEmail);
        customer.setPasswordHash(passwordEncoder.encode(customerRequestDto.password()));
        customer.setFirstName(customerRequestDto.firstName());
        customer.setLastName(customerRequestDto.lastName());
        customer.setPhoneNumber(customerRequestDto.phoneNumber());
        if (actor.isAdmin() && customerRequestDto.role() != null) {
            customer.setRole(customerRequestDto.role());
        }

        return customerMapper.toDto(customerRepository.save(customer));
    }

    @Override
    public CustomerResponseDto partialUpdateCustomer(UUID customerId, CustomerPatchRequestDto customerPatchRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only modify your own account");
        }

        Customer customer = getCustomerEntityById(customerId);
        if (!actor.isAdmin() && customerPatchRequestDto.role() != null && customerPatchRequestDto.role() != customer.getRole()) {
            throw new AccessDeniedException("Only admins can change user roles");
        }

        String normalizedUsername = customerPatchRequestDto.username() != null
                ? normalize(customerPatchRequestDto.username())
                : null;
        String normalizedEmail = customerPatchRequestDto.email() != null
                ? normalize(customerPatchRequestDto.email())
                : null;

        if (normalizedUsername != null
                && !customer.getUsername().equals(normalizedUsername)
                && customerRepository.existsByUsername(normalizedUsername)) {
            throw new CustomerAlreadyExistsException(normalizedUsername);
        }
        if (normalizedEmail != null
                && !customer.getEmail().equals(normalizedEmail)
                && customerRepository.existsByEmail(normalizedEmail)) {
            throw new CustomerAlreadyExistsException(normalizedEmail);
        }

        if (normalizedUsername != null) customer.setUsername(normalizedUsername);
        if (normalizedEmail != null) customer.setEmail(normalizedEmail);
        if (customerPatchRequestDto.password() != null) {
            customer.setPasswordHash(passwordEncoder.encode(customerPatchRequestDto.password()));
        }
        if (customerPatchRequestDto.firstName() != null) customer.setFirstName(customerPatchRequestDto.firstName());
        if (customerPatchRequestDto.lastName() != null) customer.setLastName(customerPatchRequestDto.lastName());
        if (customerPatchRequestDto.phoneNumber() != null) customer.setPhoneNumber(customerPatchRequestDto.phoneNumber());
        if (actor.isAdmin() && customerPatchRequestDto.role() != null) {
            customer.setRole(customerPatchRequestDto.role());
        }

        return customerMapper.toDto(customerRepository.save(customer));
    }

    @Override
    public void deleteCustomerById(UUID customerId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only delete your own account");
        }

        Customer customer = getCustomerEntityById(customerId);
        customerRepository.delete(customer);
    }
}
