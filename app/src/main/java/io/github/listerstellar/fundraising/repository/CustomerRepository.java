package io.github.listerstellar.fundraising.repository;

import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> getCustomerByUsername(String username);

    Optional<Customer> getCustomerByEmail(String email);

    Optional<Customer> findByUsernameOrEmail(String username, String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByRole(Role role);
}
