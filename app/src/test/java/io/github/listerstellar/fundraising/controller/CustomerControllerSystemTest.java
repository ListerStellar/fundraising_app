package io.github.listerstellar.fundraising.controller;

import io.github.listerstellar.fundraising.dto.CustomerPatchRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerRequestDto;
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
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerControllerSystemTest {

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
    private JwtService jwtService;

    private String adminBearer;

    @BeforeEach
    void setUp() {
        donationRepository.deleteAll();
        fundraisingRepository.deleteAll();
        customerRepository.deleteAll();

        Customer admin = customerRepository.save(Customer.builder()
                .username("sys_admin")
                .email("sys_admin@example.com")
                .passwordHash("hashed_admin_pw")
                .role(Role.ADMIN)
                .build());
        adminBearer = "Bearer " + jwtService.generateToken(admin);
    }

    private String bearerFor(Customer customer) {
        return "Bearer " + jwtService.generateToken(customer);
    }

    @Test
    @DisplayName("POST /api/customers as ADMIN creates customer, returns 201 Created and Location header")
    void testCreateCustomer_returns201WithLocation() throws Exception {
        CustomerRequestDto request = new CustomerRequestDto(
                "mark_smith",
                "mark@example.com",
                "secret123",
                "Mark",
                "Smith",
                "+1234567890",
                Role.USER
        );

        mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(header().string("Location", containsString("/api/customers/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.username").value("mark_smith"))
                .andExpect(jsonPath("$.email").value("mark@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("POST /api/customers with duplicate username returns 409 Conflict")
    void testCreateCustomer_duplicateUsername_returns409() throws Exception {
        customerRepository.save(Customer.builder()
                .username("duplicate_user")
                .email("first@example.com")
                .passwordHash("test_hash")
                .build());

        CustomerRequestDto duplicateRequest = new CustomerRequestDto(
                "duplicate_user",
                "second@example.com",
                "secret123",
                "John",
                "Doe",
                "+12345",
                null
        );

        mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail", containsString("duplicate_user")));
    }

    @Test
    @DisplayName("POST /api/customers with invalid email returns 400 Bad Request")
    void testCreateCustomer_invalidEmail_returns400() throws Exception {
        CustomerRequestDto invalidRequest = new CustomerRequestDto(
                "user1",
                "not-an-email",
                "secret123",
                "First",
                "Last",
                "+12345",
                null
        );

        mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    @DisplayName("GET /api/customers/{id} with non-existent ID as ADMIN returns 404 Not Found")
    void testGetCustomerById_notFound_returns404() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(get("/api/customers/{id}", nonExistentId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("DELETE /api/customers/{id} deletes own customer account and returns 204 No Content")
    void testDeleteCustomer_returns204() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("to_delete")
                .email("delete@example.com")
                .passwordHash("test_hash")
                .build());

        mockMvc.perform(delete("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customer)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/customers/{id}/favourites/{fundraisingId} adds and removes own favourite")
    void testAddAndRemoveFavourite_returns204() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("fan")
                .email("fan@example.com")
                .passwordHash("test_hash")
                .build());
        String fanBearer = bearerFor(customer);

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Wildlife Sanctuary")
                .goal(new BigDecimal("1000.00"))
                .creator(customer)
                .build());

        mockMvc.perform(post("/api/customers/{id}/favourites/{fundraisingId}", customer.getId(), campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, fanBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/customers/{id}/favourites", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, fanBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Wildlife Sanctuary"));

        mockMvc.perform(delete("/api/customers/{id}/favourites/{fundraisingId}", customer.getId(), campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, fanBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/customers/{id}/favourites", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, fanBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("POST /api/customers with duplicate email returns 409 Conflict")
    void testCreateCustomer_duplicateEmail_returns409() throws Exception {
        customerRepository.save(Customer.builder()
                .username("first_user")
                .email("duplicate@example.com")
                .passwordHash("test_hash")
                .build());

        CustomerRequestDto duplicateEmailRequest = new CustomerRequestDto(
                "second_user",
                "duplicate@example.com",
                "secret123",
                "Jane",
                "Doe",
                "+12345",
                null
        );

        mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateEmailRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail", containsString("duplicate@example.com")));
    }

    @Test
    @DisplayName("PATCH /api/customers/{id} with valid partial payload returns 200 OK and preserves other fields")
    void testPatchCustomer_validPartialPayload_returns200() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("patch_user")
                .email("patch@example.com")
                .passwordHash("test_hash")
                .firstName("Original")
                .lastName("User")
                .phoneNumber("+111222333")
                .build());

        CustomerPatchRequestDto patchRequest = new CustomerPatchRequestDto(
                null,
                null,
                null,
                "Updated",
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patchRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.getId().toString()))
                .andExpect(jsonPath("$.username").value("patch_user"))
                .andExpect(jsonPath("$.email").value("patch@example.com"))
                .andExpect(jsonPath("$.firstName").value("Updated"))
                .andExpect(jsonPath("$.lastName").value("User"))
                .andExpect(jsonPath("$.phoneNumber").value("+111222333"));
    }

    @Test
    @DisplayName("PATCH /api/customers/{id} with invalid email returns 400 Bad Request")
    void testPatchCustomer_invalidEmail_returns400() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("patch_email_user")
                .email("valid@example.com")
                .passwordHash("test_hash")
                .build());

        CustomerPatchRequestDto invalidEmailPatch = new CustomerPatchRequestDto(
                null,
                "not-a-valid-email",
                null,
                null,
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidEmailPatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH /api/customers/{id} with blank username returns 400 Bad Request")
    void testPatchCustomer_blankUsername_returns400() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("patch_blank_user")
                .email("blank@example.com")
                .passwordHash("test_hash")
                .build());

        CustomerPatchRequestDto blankUsernamePatch = new CustomerPatchRequestDto(
                "   ",
                null,
                null,
                null,
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankUsernamePatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH /api/customers/{id} with 21-char phone number (+ and 20 digits) returns 400 Bad Request")
    void testPatchCustomer_phoneOver20Chars_returns400() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("patch_phone_user")
                .email("phone@example.com")
                .passwordHash("test_hash")
                .build());

        CustomerPatchRequestDto longPhonePatch = new CustomerPatchRequestDto(
                null, null, null, null, null, "+99999999999999999999", null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(longPhonePatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.phoneNumber").exists());
    }

    @Test
    @DisplayName("DELETE /api/customers/{id} cascades created campaign, donations, and other user favourites")
    void testDeleteCustomer_withCampaignDonationsAndFavourites_returns204AndCascades() throws Exception {
        Customer customerA = customerRepository.save(Customer.builder()
                .username("creator_a")
                .email("creator_a@example.com")
                .passwordHash("test_hash")
                .build());

        Customer customerB = customerRepository.save(Customer.builder()
                .username("supporter_b")
                .email("supporter_b@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaignF = fundraisingRepository.save(Fundraising.builder()
                .name("Campaign By A")
                .goal(new BigDecimal("1000.00"))
                .creator(customerA)
                .build());

        Fundraising campaignG = fundraisingRepository.save(Fundraising.builder()
                .name("Campaign By B")
                .goal(new BigDecimal("2000.00"))
                .creator(customerB)
                .build());

        mockMvc.perform(post("/api/customers/{id}/favourites/{fundraisingId}", customerB.getId(), campaignF.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customerB)))
                .andExpect(status().isNoContent());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("50.00"))
                .customer(customerB)
                .fundraising(campaignF)
                .build());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("100.00"))
                .customer(customerA)
                .fundraising(campaignG)
                .build());

        mockMvc.perform(delete("/api/customers/{id}", customerA.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customerA)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/customers/{id}", customerA.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fundraisings/{id}", campaignF.getId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/fundraisings/{id}", campaignG.getId()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/customers/{id}/favourites", customerB.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(customerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        assertThat(donationRepository.findAll()).isEmpty();
    }
}
