package io.github.listerstellar.fundraising.controller;

import io.github.listerstellar.fundraising.dto.AuthResponseDto;
import io.github.listerstellar.fundraising.dto.CustomerPatchRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerRequestDto;
import io.github.listerstellar.fundraising.dto.DonationPatchRequestDto;
import io.github.listerstellar.fundraising.dto.DonationRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingPatchRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingRequestDto;
import io.github.listerstellar.fundraising.dto.LoginRequestDto;
import io.github.listerstellar.fundraising.dto.RegisterRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import io.github.listerstellar.fundraising.repository.DonationRepository;
import io.github.listerstellar.fundraising.repository.FundraisingRepository;
import io.github.listerstellar.fundraising.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndAuthorizationSystemTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private FundraisingRepository fundraisingRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private Customer admin;
    private String adminBearer;

    @BeforeEach
    void setUp() {
        donationRepository.deleteAll();
        fundraisingRepository.deleteAll();
        customerRepository.deleteAll();

        admin = customerRepository.save(Customer.builder()
                .username("admin_user")
                .email("admin_user@example.com")
                .passwordHash(passwordEncoder.encode("adminPass123"))
                .role(Role.ADMIN)
                .build());
        adminBearer = "Bearer " + jwtService.generateToken(admin);
    }

    @Test
    @DisplayName("Register stores BCrypt salted hash, login works by username AND email, wrong password returns 401")
    void testRegisterAndLoginFlow() throws Exception {
        RegisterRequestDto register = new RegisterRequestDto(
                "alice_reg",
                "alice_reg@example.com",
                "mySecret99",
                "Alice",
                "Wonder",
                "+420111222333"
        );

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.customer.username").value("alice_reg"))
                .andExpect(jsonPath("$.customer.role").value("USER"))
                .andExpect(jsonPath("$.customer.passwordHash").doesNotExist())
                .andReturn();

        Customer stored = customerRepository.getCustomerByUsername("alice_reg").orElseThrow();
        assertThat(stored.getPasswordHash()).isNotEqualTo("mySecret99");
        assertThat(stored.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches("mySecret99", stored.getPasswordHash())).isTrue();

        AuthResponseDto authResp = objectMapper.readValue(regResult.getResponse().getContentAsString(), AuthResponseDto.class);

        // /api/auth/me works with issued JWT
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authResp.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice_reg"));

        // Login by username (case-insensitive)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequestDto("ALICE_REG", "mySecret99"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Login by email (case-insensitive)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequestDto("ALICE_REG@EXAMPLE.COM", "mySecret99"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Duplicate registration with uppercase email/username -> 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequestDto("ALICE_REG", "other@example.com", "pass1234", null, null, null))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequestDto("other_user", "ALICE_REG@EXAMPLE.COM", "pass1234", null, null, null))))
                .andExpect(status().isConflict());

        // Malformed JSON includes timestamp in RFC 7807 ProblemDetail
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        // Wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequestDto("alice_reg", "wrongPassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Anonymous user can read fundraisings, donations, customer by ID, but gets 401 on protected endpoints")
    void testAnonymousAccessMatrix() throws Exception {
        Customer user = customerRepository.save(Customer.builder()
                .username("public_creator")
                .email("pub@example.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .build());
        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Open Campaign")
                .goal(new BigDecimal("1000.00"))
                .creator(user)
                .build());
        Donation donation = donationRepository.save(Donation.builder()
                .amount(new BigDecimal("50.00"))
                .customer(user)
                .fundraising(campaign)
                .build());

        // Allowed for anonymous
        mockMvc.perform(get("/api/fundraisings")).andExpect(status().isOk());
        mockMvc.perform(get("/api/fundraisings/{id}", campaign.getId())).andExpect(status().isOk());
        mockMvc.perform(get("/api/fundraisings/{id}/top-donors", campaign.getId())).andExpect(status().isOk());
        mockMvc.perform(get("/api/donations")).andExpect(status().isOk());
        mockMvc.perform(get("/api/donations/{id}", donation.getId())).andExpect(status().isOk());

        // Blocked for anonymous -> 401
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/customers/{id}", user.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/customers/search").param("username", "public_creator")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fundraisings/{id}/favoured", campaign.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/fundraisings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FundraisingRequestDto("X", new BigDecimal("100"), null, null))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/donations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DonationRequestDto(new BigDecimal("10"), null, null, campaign.getId()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/customers/{id}", user.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("USER can manage own resources, gets 403 on admin endpoints and foreign resources, and deleted account JWT becomes 401")
    void testUserOwnershipAndRestrictions() throws Exception {
        Customer alice = customerRepository.save(Customer.builder()
                .username("alice_u")
                .email("alice_u@example.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.USER)
                .build());
        Customer bob = customerRepository.save(Customer.builder()
                .username("bob_u")
                .email("bob_u@example.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.USER)
                .build());

        String aliceBearer = "Bearer " + jwtService.generateToken(alice);

        Fundraising bobCampaign = fundraisingRepository.save(Fundraising.builder()
                .name("Bob Campaign")
                .goal(new BigDecimal("1000.00"))
                .creator(bob)
                .build());
        Donation bobDonation = donationRepository.save(Donation.builder()
                .amount(new BigDecimal("25.00"))
                .customer(bob)
                .fundraising(bobCampaign)
                .build());

        // USER forbidden on ADMIN endpoints
        mockMvc.perform(get("/api/customers").header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/customers/search").param("username", "bob_u").header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/fundraisings/{id}/favoured", bobCampaign.getId()).header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CustomerRequestDto("newu", "newu@e.com", "pass123", null, null, null, Role.USER))))
                .andExpect(status().isForbidden());

        // USER can read own profile, forbidden on another user's profile
        mockMvc.perform(get("/api/customers/{id}", alice.getId()).header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/customers/{id}", bob.getId()).header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());

        // USER forbidden on foreign account, favourites, campaign, donation, and role escalation
        mockMvc.perform(patch("/api/customers/{id}", bob.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CustomerPatchRequestDto(null, null, null, "Hack", null, null, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/customers/{id}", alice.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CustomerPatchRequestDto(null, null, null, null, null, null, Role.ADMIN))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers/{id}/favourites/{fid}", bob.getId(), bobCampaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/fundraisings/{id}", bobCampaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FundraisingPatchRequestDto("Stolen", null, null, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/fundraisings/{id}", bobCampaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/donations/{id}", bobDonation.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DonationPatchRequestDto(new BigDecimal("999"), null, null, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/donations/{id}", bobDonation.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isForbidden());

        // USER deletes own account -> old JWT immediately returns 401
        mockMvc.perform(delete("/api/customers/{id}", alice.getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, aliceBearer))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("ADMIN can access admin endpoints and modify/delete any user's resources")
    void testAdminFullAccess() throws Exception {
        Customer user = customerRepository.save(Customer.builder()
                .username("regular_u")
                .email("regular_u@example.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.USER)
                .build());
        Fundraising userCampaign = fundraisingRepository.save(Fundraising.builder()
                .name("User Campaign")
                .goal(new BigDecimal("1000.00"))
                .creator(user)
                .build());

        mockMvc.perform(get("/api/customers").header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/customers/search").param("username", "regular_u").header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/fundraisings/{id}/favoured", userCampaign.getId()).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk());

        // Admin promotes user to ADMIN and deletes user's campaign
        mockMvc.perform(patch("/api/customers/{id}", user.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CustomerPatchRequestDto(null, null, null, null, null, null, Role.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(delete("/api/fundraisings/{id}", userCampaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNoContent());
    }
}
