package io.github.listerstellar.fundraising.mapper;

import io.github.listerstellar.fundraising.dto.CustomerRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.dto.RegisterRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.entity.Role;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class CustomerMapper {

    public CustomerResponseDto toDto(Customer customer) {
        if (customer == null) { return null; }

        Set<UUID> favouriteFundraisings = customer.getFavouriteFundraisings().isEmpty()
                ? new HashSet<>()
                : customer.getFavouriteFundraisings().stream()
                        .map(Fundraising::getId)
                        .collect(Collectors.toSet());

        return new CustomerResponseDto(
                customer.getId(),
                customer.getUsername(),
                customer.getEmail(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getPhoneNumber(),
                customer.getRole(),
                favouriteFundraisings
        );
    }

    public Customer toEntity(CustomerRequestDto customerRequestDto, String passwordHash, Role role) {
        if (customerRequestDto == null) { return null; }
        return Customer.builder()
                .username(customerRequestDto.username())
                .email(customerRequestDto.email())
                .passwordHash(passwordHash)
                .firstName(customerRequestDto.firstName())
                .lastName(customerRequestDto.lastName())
                .phoneNumber(customerRequestDto.phoneNumber())
                .role(role != null ? role : Role.USER)
                .build();
    }

    public Customer toEntity(RegisterRequestDto registerRequestDto, String passwordHash) {
        if (registerRequestDto == null) { return null; }
        return Customer.builder()
                .username(registerRequestDto.username())
                .email(registerRequestDto.email())
                .passwordHash(passwordHash)
                .firstName(registerRequestDto.firstName())
                .lastName(registerRequestDto.lastName())
                .phoneNumber(registerRequestDto.phoneNumber())
                .role(Role.USER)
                .build();
    }
}
