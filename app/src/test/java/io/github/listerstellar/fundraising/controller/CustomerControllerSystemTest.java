package io.github.listerstellar.fundraising.controller;

import tools.jackson.databind.ObjectMapper;
import io.github.listerstellar.fundraising.dto.CustomerPatchRequestDto;
import io.github.listerstellar.fundraising.dto.CustomerRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.repository.CustomerRepository;
import io.github.listerstellar.fundraising.repository.DonationRepository;
import io.github.listerstellar.fundraising.repository.FundraisingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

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

    @BeforeEach
    void setUp() {
        donationRepository.deleteAll();
        fundraisingRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("POST /api/customers creates customer, returns 201 Created and Location header")
    void testCreateCustomer_returns201WithLocation() throws Exception {
        CustomerRequestDto request = new CustomerRequestDto(
                "mark_smith",
                "mark@example.com",
                "Mark",
                "Smith",
                "+1234567890"
        );

        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(header().string("Location", containsString("/api/customers/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.username").value("mark_smith"))
                .andExpect(jsonPath("$.email").value("mark@example.com"));
    }

    @Test
    @DisplayName("POST /api/customers with duplicate username returns 409 Conflict")
    void testCreateCustomer_duplicateUsername_returns409() throws Exception {
        Customer existing = customerRepository.save(Customer.builder()
                .username("duplicate_user")
                .email("first@example.com")
                .build());

        CustomerRequestDto duplicateRequest = new CustomerRequestDto(
                "duplicate_user",
                "second@example.com",
                "John",
                "Doe",
                "+12345"
        );

        mockMvc.perform(post("/api/customers")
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
                "First",
                "Last",
                "+12345"
        );

        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    @DisplayName("GET /api/customers/{id} with non-existent ID returns 404 Not Found")
    void testGetCustomerById_notFound_returns404() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(get("/api/customers/{id}", nonExistentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("DELETE /api/customers/{id} deletes customer and returns 204 No Content")
    void testDeleteCustomer_returns204() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("to_delete")
                .email("delete@example.com")
                .build());

        mockMvc.perform(delete("/api/customers/{id}", customer.getId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/customers/{id}", customer.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/customers/{id}/favourites/{fundraisingId} adds favourite and returns 204")
    void testAddAndRemoveFavourite_returns204() throws Exception {
        Customer customer = customerRepository.save(Customer.builder()
                .username("fan")
                .email("fan@example.com")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Wildlife Sanctuary")
                .goal(new BigDecimal("1000.00"))
                .creator(customer)
                .build());

        // Add favourite
        mockMvc.perform(post("/api/customers/{id}/favourites/{fundraisingId}", customer.getId(), campaign.getId()))
                .andExpect(status().isNoContent());

        // Check favourite exists
        mockMvc.perform(get("/api/customers/{id}/favourites", customer.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Wildlife Sanctuary"));

        // Remove favourite
        mockMvc.perform(delete("/api/customers/{id}/favourites/{fundraisingId}", customer.getId(), campaign.getId()))
                .andExpect(status().isNoContent());

        // Check empty favourites
        mockMvc.perform(get("/api/customers/{id}/favourites", customer.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("POST /api/customers with duplicate email returns 409 Conflict")
    void testCreateCustomer_duplicateEmail_returns409() throws Exception {
        customerRepository.save(Customer.builder()
                .username("first_user")
                .email("duplicate@example.com")
                .build());

        CustomerRequestDto duplicateEmailRequest = new CustomerRequestDto(
                "second_user",
                "duplicate@example.com",
                "Jane",
                "Doe",
                "+12345"
        );

        mockMvc.perform(post("/api/customers")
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
                .firstName("Original")
                .lastName("User")
                .phoneNumber("+111222333")
                .build());

        CustomerPatchRequestDto patchRequest = new CustomerPatchRequestDto(
                null,
                null,
                "Updated",
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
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
                .build());

        CustomerPatchRequestDto invalidEmailPatch = new CustomerPatchRequestDto(
                null,
                "not-a-valid-email",
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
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
                .build());

        CustomerPatchRequestDto blankUsernamePatch = new CustomerPatchRequestDto(
                "   ",
                null,
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/customers/{id}", customer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankUsernamePatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("DELETE /api/customers/{id} cascades created campaign, donations, and other user favourites")
    void testDeleteCustomer_withCampaignDonationsAndFavourites_returns204AndCascades() throws Exception {
        Customer customerA = customerRepository.save(Customer.builder()
                .username("creator_a")
                .email("creator_a@example.com")
                .build());

        Customer customerB = customerRepository.save(Customer.builder()
                .username("supporter_b")
                .email("supporter_b@example.com")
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

        // Customer B favourites A's campaign via API
        mockMvc.perform(post("/api/customers/{id}/favourites/{fundraisingId}", customerB.getId(), campaignF.getId()))
                .andExpect(status().isNoContent());

        // B donates to A's campaign, and A donates to B's campaign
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

        // Delete Customer A
        mockMvc.perform(delete("/api/customers/{id}", customerA.getId()))
                .andExpect(status().isNoContent());

        // Customer A and Campaign F are deleted
        mockMvc.perform(get("/api/customers/{id}", customerA.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fundraisings/{id}", campaignF.getId()))
                .andExpect(status().isNotFound());

        // Customer B and Campaign G still exist, and B's favourites no longer contain Campaign F
        mockMvc.perform(get("/api/fundraisings/{id}", campaignG.getId()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/customers/{id}/favourites", customerB.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // All donations referencing A or F were cascade-deleted
        assertThat(donationRepository.findAll()).isEmpty();
    }
}
