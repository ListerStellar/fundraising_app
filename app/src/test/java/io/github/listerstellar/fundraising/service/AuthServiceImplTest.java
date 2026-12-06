package io.github.listerstellar.fundraising.service;

import io.github.listerstellar.fundraising.dto.AuthResponseDto;
import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.dto.LoginRequestDto;
import io.github.listerstellar.fundraising.dto.RegisterRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.exception.CustomerAlreadyExistsException;
import io.github.listerstellar.fundraising.mapper.CustomerMapper;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.security.JwtService;
import io.github.listerstellar.fundraising.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerMapper customerMapper;

    @Mock
    private CustomerService customerService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    @DisplayName("register hashes password with PasswordEncoder, saves USER, and returns JWT")
    void register_success() {
        RegisterRequestDto request = new RegisterRequestDto("alice", "alice@example.com", "strongPass1", "Alice", "Smith", "+420123456");
        UUID id = UUID.randomUUID();
        Customer entity = Customer.builder().id(id).username("alice").email("alice@example.com").passwordHash("$2a$10$hashed").role(Role.USER).build();
        CustomerResponseDto responseDto = new CustomerResponseDto(id, "alice", "alice@example.com", "Alice", "Smith", "+420123456", Role.USER, Set.of());

        when(customerRepository.existsByUsername("alice")).thenReturn(false);
        when(customerRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strongPass1")).thenReturn("$2a$10$hashed");
        when(customerMapper.toEntity(request, "$2a$10$hashed")).thenReturn(entity);
        when(customerRepository.save(entity)).thenReturn(entity);
        when(jwtService.generateToken(entity)).thenReturn("jwt-token-value");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);
        when(customerMapper.toDto(entity)).thenReturn(responseDto);

        AuthResponseDto result = authService.register(request);

        assertThat(result.accessToken()).isEqualTo("jwt-token-value");
        assertThat(result.tokenType()).isEqualTo("Bearer");
        assertThat(result.customer().role()).isEqualTo(Role.USER);
        verify(passwordEncoder).encode("strongPass1");
        verify(customerRepository).save(entity);
    }

    @Test
    @DisplayName("register throws CustomerAlreadyExistsException when email is already registered")
    void register_duplicateEmail_throwsException() {
        RegisterRequestDto request = new RegisterRequestDto("alice", "alice@example.com", "strongPass1", null, null, null);
        when(customerRepository.existsByUsername("alice")).thenReturn(false);
        when(customerRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(CustomerAlreadyExistsException.class);
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("login authenticates by username or email and returns JWT")
    void login_success() {
        UUID id = UUID.randomUUID();
        Customer customer = Customer.builder().id(id).username("alice").email("alice@example.com").passwordHash("$2a$10$hashed").role(Role.USER).build();
        CustomerResponseDto responseDto = new CustomerResponseDto(id, "alice", "alice@example.com", null, null, null, Role.USER, Set.of());

        when(customerRepository.findByUsernameOrEmail("alice@example.com", "alice@example.com")).thenReturn(Optional.of(customer));
        when(passwordEncoder.matches("strongPass1", "$2a$10$hashed")).thenReturn(true);
        when(jwtService.generateToken(customer)).thenReturn("jwt-token-value");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);
        when(customerMapper.toDto(customer)).thenReturn(responseDto);

        AuthResponseDto result = authService.login(new LoginRequestDto("alice@example.com", "strongPass1"));

        assertThat(result.accessToken()).isEqualTo("jwt-token-value");
        assertThat(result.customer().username()).isEqualTo("alice");
    }

    @Test
    @DisplayName("login throws BadCredentialsException when password does not match")
    void login_wrongPassword_throwsBadCredentials() {
        Customer customer = Customer.builder().id(UUID.randomUUID()).username("alice").email("alice@example.com").passwordHash("$2a$10$hashed").role(Role.USER).build();

        when(customerRepository.findByUsernameOrEmail("alice", "alice")).thenReturn(Optional.of(customer));
        when(passwordEncoder.matches("wrong", "$2a$10$hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequestDto("alice", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
