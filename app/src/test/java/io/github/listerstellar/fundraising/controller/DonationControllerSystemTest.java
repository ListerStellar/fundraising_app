package io.github.listerstellar.fundraising.controller;

import io.github.listerstellar.fundraising.dto.DonationPatchRequestDto;
import io.github.listerstellar.fundraising.dto.DonationRequestDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DonationControllerSystemTest {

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

    @BeforeEach
    void setUp() {
        donationRepository.deleteAll();
        fundraisingRepository.deleteAll();
        customerRepository.deleteAll();
    }

    private String bearerFor(Customer customer) {
        return "Bearer " + jwtService.generateToken(customer);
    }

    @Test
    @DisplayName("POST /api/donations creates donation and returns 201 Created with Location header")
    void testCreateDonation_returns201WithLocation() throws Exception {
        Customer donor = customerRepository.save(Customer.builder().username("generous_donor").email("gen@mail.com").passwordHash("test_hash").build());
        Customer creator = customerRepository.save(Customer.builder().username("creator").email("cr@mail.com").passwordHash("test_hash").build());
        Fundraising campaign = fundraisingRepository.save(Fundraising.builder().name("Disaster Relief").goal(new BigDecimal("10000.00")).creator(creator).build());

        DonationRequestDto request = new DonationRequestDto(
                new BigDecimal("200.00"),
                "Keep going!",
                null,
                campaign.getId()
        );

        mockMvc.perform(post("/api/donations")
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(donor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(header().string("Location", containsString("/api/donations/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.amount").value(200.00))
                .andExpect(jsonPath("$.donationDate").isNotEmpty())
                .andExpect(jsonPath("$.customerId").value(donor.getId().toString()))
                .andExpect(jsonPath("$.customerUsername").value("generous_donor"))
                .andExpect(jsonPath("$.fundraisingId").value(campaign.getId().toString()));
    }

    @Test
    @DisplayName("GET /api/donations filtered by customerId returns matching donations")
    void testGetDonations_filteredByCustomer() throws Exception {
        Customer donor = customerRepository.save(Customer.builder().username("donor1").email("d1@mail.com").passwordHash("test_hash").build());
        Customer creator = customerRepository.save(Customer.builder().username("creator").email("cr@mail.com").passwordHash("test_hash").build());
        Fundraising campaign = fundraisingRepository.save(Fundraising.builder().name("Earthquake").goal(new BigDecimal("5000.00")).creator(creator).build());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("75.00"))
                .customer(donor)
                .fundraising(campaign)
                .build());

        mockMvc.perform(get("/api/donations").param("customerId", donor.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(75.00));
    }

    @Test
    @DisplayName("PATCH /api/donations/{id} with zero amount returns 400 Bad Request")
    void testPatchDonation_zeroAmount_returns400() throws Exception {
        Customer donor = customerRepository.save(Customer.builder().username("donor_patch_1").email("dp1@mail.com").passwordHash("test_hash").build());
        Customer creator = customerRepository.save(Customer.builder().username("creator_patch_1").email("cp1@mail.com").passwordHash("test_hash").build());
        Fundraising campaign = fundraisingRepository.save(Fundraising.builder().name("Food Bank").goal(new BigDecimal("2000.00")).creator(creator).build());

        Donation donation = donationRepository.save(Donation.builder()
                .amount(new BigDecimal("50.00"))
                .description("Happy to help")
                .customer(donor)
                .fundraising(campaign)
                .build());

        DonationPatchRequestDto invalidPatch = new DonationPatchRequestDto(
                BigDecimal.ZERO,
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/donations/{id}", donation.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(donor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidPatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH /api/donations/{id} with valid partial payload returns 200 OK and preserves other fields")
    void testPatchDonation_validPartialPayload_returns200() throws Exception {
        Customer donor = customerRepository.save(Customer.builder().username("donor_patch_2").email("dp2@mail.com").passwordHash("test_hash").build());
        Customer creator = customerRepository.save(Customer.builder().username("creator_patch_2").email("cp2@mail.com").passwordHash("test_hash").build());
        Fundraising campaign = fundraisingRepository.save(Fundraising.builder().name("Medical Aid").goal(new BigDecimal("5000.00")).creator(creator).build());

        Donation donation = donationRepository.save(Donation.builder()
                .amount(new BigDecimal("50.00"))
                .description("Stay strong")
                .customer(donor)
                .fundraising(campaign)
                .build());

        DonationPatchRequestDto validPatch = new DonationPatchRequestDto(
                new BigDecimal("125.00"),
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/donations/{id}", donation.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(donor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validPatch)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(donation.getId().toString()))
                .andExpect(jsonPath("$.amount").value(125.00))
                .andExpect(jsonPath("$.description").value("Stay strong"))
                .andExpect(jsonPath("$.customerId").value(donor.getId().toString()))
                .andExpect(jsonPath("$.fundraisingId").value(campaign.getId().toString()));
    }
}
