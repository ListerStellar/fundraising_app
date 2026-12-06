package io.github.listerstellar.fundraising.security;

import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.security.admin.username:admin}")
    private String adminUsername;

    @Value("${app.security.admin.email:admin@example.com}")
    private String adminEmail;

    @Value("${app.security.admin.password:admin123}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (customerRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        String normalizedUsername = adminUsername.trim().toLowerCase(Locale.ROOT);
        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (customerRepository.existsByUsername(normalizedUsername) || customerRepository.existsByEmail(normalizedEmail)) {
            log.warn("Default admin username or email is already taken; skipping admin seeding.");
            return;
        }
        Customer admin = Customer.builder()
                .username(normalizedUsername)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .firstName("System")
                .lastName("Administrator")
                .role(Role.ADMIN)
                .build();
        customerRepository.save(admin);
        log.info("Seeded default ADMIN account '{}'", normalizedUsername);
    }
}
