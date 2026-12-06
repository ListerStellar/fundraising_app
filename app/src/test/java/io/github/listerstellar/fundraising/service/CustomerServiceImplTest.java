package io.github.listerstellar.fundraising.service;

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
import io.github.listerstellar.fundraising.service.impl.CustomerServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceImplTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerMapper customerMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private CustomerServiceImpl customerService;

    private AuthenticatedUser adminUser() {
        return new AuthenticatedUser(UUID.randomUUID(), "admin", Role.ADMIN);
    }

    @Test
    @DisplayName("getCustomers returns mapped customer DTO list")
    void getCustomers_returnsList() {
        Customer customer = Customer.builder().id(UUID.randomUUID()).username("john").email("john@example.com").passwordHash("hash").role(Role.USER).build();
        CustomerResponseDto dto = new CustomerResponseDto(customer.getId(), "john", "john@example.com", "John", "Doe", "+123456", Role.USER, Collections.emptySet());

        when(customerRepository.findAll()).thenReturn(List.of(customer));
        when(customerMapper.toDto(customer)).thenReturn(dto);

        List<CustomerResponseDto> result = customerService.getCustomers();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().username()).isEqualTo("john");
    }

    @Test
    @DisplayName("getCustomerById returns customer when owner requests own profile")
    void getCustomerById_found() {
        UUID id = UUID.randomUUID();
        Customer customer = Customer.builder().id(id).username("john").email("john@example.com").passwordHash("hash").role(Role.USER).build();
        CustomerResponseDto dto = new CustomerResponseDto(id, "john", "john@example.com", "John", "Doe", "+123456", Role.USER, Collections.emptySet());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(id, "john", Role.USER));
        when(customerRepository.findById(id)).thenReturn(Optional.of(customer));
        when(customerMapper.toDto(customer)).thenReturn(dto);

        CustomerResponseDto result = customerService.getCustomerById(id);

        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(id);
    }

    @Test
    @DisplayName("getCustomerById throws AccessDeniedException when USER requests another user's profile")
    void getCustomerById_otherUser_throwsAccessDenied() {
        UUID targetId = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "other", Role.USER));

        assertThatThrownBy(() -> customerService.getCustomerById(targetId))
                .isInstanceOf(AccessDeniedException.class);
        verify(customerRepository, never()).findById(any());
    }

    @Test
    @DisplayName("getCustomerById throws EntityNotFoundException when not found")
    void getCustomerById_notFound_throwsException() {
        UUID id = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(adminUser());
        when(customerRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.getCustomerById(id))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    @DisplayName("createCustomer succeeds as admin when username and email are unique")
    void createCustomer_success() {
        CustomerRequestDto requestDto = new CustomerRequestDto("john", "john@example.com", "secret123", "John", "Doe", "+123456", Role.USER);
        Customer entity = Customer.builder().id(UUID.randomUUID()).username("john").email("john@example.com").passwordHash("encoded").role(Role.USER).build();
        CustomerResponseDto responseDto = new CustomerResponseDto(entity.getId(), "john", "john@example.com", "John", "Doe", "+123456", Role.USER, Set.of());

        when(currentUserProvider.requireCurrentUser()).thenReturn(adminUser());
        when(customerRepository.existsByUsername("john")).thenReturn(false);
        when(customerRepository.existsByEmail("john@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded");
        when(customerMapper.toEntity(requestDto, "encoded", Role.USER)).thenReturn(entity);
        when(customerRepository.save(entity)).thenReturn(entity);
        when(customerMapper.toDto(entity)).thenReturn(responseDto);

        CustomerResponseDto result = customerService.createCustomer(requestDto);

        assertThat(result).isNotNull();
        assertThat(result.username()).isEqualTo("john");
        verify(customerRepository).save(entity);
    }

    @Test
    @DisplayName("createCustomer throws AccessDeniedException when called by regular USER")
    void createCustomer_asUser_throwsAccessDenied() {
        CustomerRequestDto requestDto = new CustomerRequestDto("john", "john@example.com", "secret123", "John", "Doe", "+123456", Role.USER);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "user", Role.USER));

        assertThatThrownBy(() -> customerService.createCustomer(requestDto))
                .isInstanceOf(AccessDeniedException.class);
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("createCustomer throws CustomerAlreadyExistsException when username already taken")
    void createCustomer_duplicateUsername_throwsException() {
        CustomerRequestDto requestDto = new CustomerRequestDto("john", "john@example.com", "secret123", "John", "Doe", "+123456", Role.USER);
        when(currentUserProvider.requireCurrentUser()).thenReturn(adminUser());
        when(customerRepository.existsByUsername("john")).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer(requestDto))
                .isInstanceOf(CustomerAlreadyExistsException.class)
                .hasMessageContaining("john");

        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("createCustomer throws CustomerAlreadyExistsException when email already taken")
    void createCustomer_duplicateEmail_throwsException() {
        CustomerRequestDto requestDto = new CustomerRequestDto("john", "john@example.com", "secret123", "John", "Doe", "+123456", Role.USER);
        when(currentUserProvider.requireCurrentUser()).thenReturn(adminUser());
        when(customerRepository.existsByUsername("john")).thenReturn(false);
        when(customerRepository.existsByEmail("john@example.com")).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer(requestDto))
                .isInstanceOf(CustomerAlreadyExistsException.class)
                .hasMessageContaining("john@example.com");

        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateCustomer throws CustomerAlreadyExistsException when email already taken by other")
    void updateCustomer_duplicateEmail_throwsException() {
        UUID id = UUID.randomUUID();
        Customer existing = Customer.builder().id(id).username("john").email("old@example.com").passwordHash("hash").role(Role.USER).build();
        CustomerRequestDto updateDto = new CustomerRequestDto("john", "taken@example.com", "newpass123", "John", "Doe", "+123456", null);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(id, "john", Role.USER));
        when(customerRepository.findById(id)).thenReturn(Optional.of(existing));
        when(customerRepository.existsByEmail("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> customerService.updateCustomer(id, updateDto))
                .isInstanceOf(CustomerAlreadyExistsException.class)
                .hasMessageContaining("taken@example.com");

        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("partialUpdateCustomer updates only provided non-null fields for own account")
    void partialUpdateCustomer_success() {
        UUID id = UUID.randomUUID();
        Customer existing = Customer.builder()
                .id(id)
                .username("john")
                .email("john@example.com")
                .passwordHash("oldHash")
                .firstName("OldFirst")
                .lastName("Doe")
                .phoneNumber("+123456")
                .role(Role.USER)
                .build();
        CustomerPatchRequestDto patchDto = new CustomerPatchRequestDto(null, null, null, "NewFirst", null, null, null);
        CustomerResponseDto responseDto = new CustomerResponseDto(id, "john", "john@example.com", "NewFirst", "Doe", "+123456", Role.USER, Set.of());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(id, "john", Role.USER));
        when(customerRepository.findById(id)).thenReturn(Optional.of(existing));
        when(customerRepository.save(existing)).thenReturn(existing);
        when(customerMapper.toDto(existing)).thenReturn(responseDto);

        CustomerResponseDto result = customerService.partialUpdateCustomer(id, patchDto);

        assertThat(result.firstName()).isEqualTo("NewFirst");
        assertThat(existing.getFirstName()).isEqualTo("NewFirst");
        assertThat(existing.getUsername()).isEqualTo("john");
        verify(customerRepository).save(existing);
    }

    @Test
    @DisplayName("partialUpdateCustomer throws AccessDeniedException when USER tries to modify another user")
    void partialUpdateCustomer_otherUser_throwsAccessDenied() {
        UUID targetId = UUID.randomUUID();
        UUID callerId = UUID.randomUUID();
        CustomerPatchRequestDto patchDto = new CustomerPatchRequestDto(null, null, null, "Hack", null, null, null);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(callerId, "other", Role.USER));

        assertThatThrownBy(() -> customerService.partialUpdateCustomer(targetId, patchDto))
                .isInstanceOf(AccessDeniedException.class);
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("partialUpdateCustomer throws AccessDeniedException when USER tries to escalate role to ADMIN")
    void partialUpdateCustomer_roleEscalation_throwsAccessDenied() {
        UUID id = UUID.randomUUID();
        Customer existing = Customer.builder().id(id).username("john").email("john@example.com").passwordHash("hash").role(Role.USER).build();
        CustomerPatchRequestDto patchDto = new CustomerPatchRequestDto(null, null, null, null, null, null, Role.ADMIN);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(id, "john", Role.USER));
        when(customerRepository.findById(id)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> customerService.partialUpdateCustomer(id, patchDto))
                .isInstanceOf(AccessDeniedException.class);
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("deleteCustomerById deletes when owner exists")
    void deleteCustomerById_success() {
        UUID id = UUID.randomUUID();
        Customer existing = Customer.builder().id(id).username("john").email("john@example.com").passwordHash("hash").role(Role.USER).build();

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(id, "john", Role.USER));
        when(customerRepository.findById(id)).thenReturn(Optional.of(existing));

        customerService.deleteCustomerById(id);

        verify(customerRepository).delete(existing);
    }

    @Test
    @DisplayName("deleteCustomerById throws EntityNotFoundException when customer does not exist")
    void deleteCustomerById_notFound_throwsException() {
        UUID id = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(adminUser());
        when(customerRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.deleteCustomerById(id))
                .isInstanceOf(EntityNotFoundException.class);

        verify(customerRepository, never()).delete(any());
    }
}
