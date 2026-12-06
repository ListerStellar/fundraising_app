package io.github.listerstellar.fundraising.controller;

import io.github.listerstellar.fundraising.dto.FundraisingPatchRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingRequestDto;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class FundraisingControllerSystemTest {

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
    @DisplayName("POST /api/fundraisings creates campaign and returns 201 Created with Location header")
    void testCreateFundraising_returns201WithLocation() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("creator")
                .email("creator@example.com")
                .passwordHash("test_hash")
                .build());

        FundraisingRequestDto request = new FundraisingRequestDto(
                "School Books Drive",
                new BigDecimal("5000.00"),
                "Buying textbooks for local schools",
                null
        );

        mockMvc.perform(post("/api/fundraisings")
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(creator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(header().string("Location", containsString("/api/fundraisings/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("School Books Drive"))
                .andExpect(jsonPath("$.goal").value(5000.00))
                .andExpect(jsonPath("$.creatorId").value(creator.getId().toString()))
                .andExpect(jsonPath("$.creatorUsername").value("creator"));
    }

    @Test
    @DisplayName("GET /api/fundraisings/{id}/top-donors returns ranked top donors via HTTP")
    void testGetTopDonors_returnsRankedList() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("organizer")
                .email("organizer@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Cancer Research")
                .goal(new BigDecimal("50000.00"))
                .creator(creator)
                .build());

        Customer donor1 = customerRepository.save(Customer.builder()
                .username("top_donor")
                .email("top@example.com")
                .passwordHash("test_hash")
                .firstName("Elon")
                .lastName("Musk")
                .build());

        Customer donor2 = customerRepository.save(Customer.builder()
                .username("regular_donor")
                .email("regular@example.com")
                .passwordHash("test_hash")
                .firstName("Bill")
                .lastName("Gates")
                .build());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("1000.00"))
                .customer(donor1)
                .fundraising(campaign)
                .build());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("250.00"))
                .customer(donor2)
                .fundraising(campaign)
                .build());

        mockMvc.perform(get("/api/fundraisings/{id}/top-donors", campaign.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].username").value("top_donor"))
                .andExpect(jsonPath("$[0].totalDonated").value(1000.00))
                .andExpect(jsonPath("$[1].username").value("regular_donor"))
                .andExpect(jsonPath("$[1].totalDonated").value(250.00));
    }

    @Test
    @DisplayName("DELETE /api/fundraisings/{id} cascades donations and removes campaign from customer favourites")
    void testDeleteFundraising_favouritedAndWithDonations_returns204AndCascades() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("campaign_creator")
                .email("campaign_creator@example.com")
                .passwordHash("test_hash")
                .build());

        Customer fan = customerRepository.save(Customer.builder()
                .username("campaign_fan")
                .email("campaign_fan@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Ocean Cleanup")
                .goal(new BigDecimal("15000.00"))
                .creator(creator)
                .build());

        mockMvc.perform(post("/api/customers/{id}/favourites/{fundraisingId}", fan.getId(), campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(fan)))
                .andExpect(status().isNoContent());

        donationRepository.save(Donation.builder()
                .amount(new BigDecimal("300.00"))
                .customer(fan)
                .fundraising(campaign)
                .build());

        mockMvc.perform(delete("/api/fundraisings/{id}", campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(creator)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/fundraisings/{id}", campaign.getId()))
                .andExpect(status().isNotFound());

        assertThat(donationRepository.findAll()).isEmpty();

        mockMvc.perform(get("/api/customers/{id}/favourites", fan.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(fan)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("PATCH /api/fundraisings/{id} with goal below minimum returns 400 Bad Request")
    void testPatchFundraising_invalidGoal_returns400() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("patch_creator_1")
                .email("patch_creator_1@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Library Fund")
                .goal(new BigDecimal("500.00"))
                .description("Books for kids")
                .creator(creator)
                .build());

        FundraisingPatchRequestDto invalidGoalPatch = new FundraisingPatchRequestDto(
                null,
                new BigDecimal("2.00"),
                null,
                null
        );

        mockMvc.perform(patch("/api/fundraisings/{id}", campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(creator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidGoalPatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH /api/fundraisings/{id} with blank name returns 400 Bad Request")
    void testPatchFundraising_blankName_returns400() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("patch_creator_2")
                .email("patch_creator_2@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Park Restoration")
                .goal(new BigDecimal("500.00"))
                .description("Planting flowers")
                .creator(creator)
                .build());

        FundraisingPatchRequestDto blankNamePatch = new FundraisingPatchRequestDto(
                "   ",
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/fundraisings/{id}", campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(creator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankNamePatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("PATCH /api/fundraisings/{id} with valid partial payload returns 200 OK and preserves other fields")
    void testPatchFundraising_validPartialPayload_returns200() throws Exception {
        Customer creator = customerRepository.save(Customer.builder()
                .username("patch_creator_3")
                .email("patch_creator_3@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising campaign = fundraisingRepository.save(Fundraising.builder()
                .name("Solar Roof")
                .goal(new BigDecimal("3000.00"))
                .description("Green energy")
                .creator(creator)
                .build());

        FundraisingPatchRequestDto validPatch = new FundraisingPatchRequestDto(
                "Solar Roof Phase 2",
                null,
                null,
                null
        );

        mockMvc.perform(patch("/api/fundraisings/{id}", campaign.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearerFor(creator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validPatch)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(campaign.getId().toString()))
                .andExpect(jsonPath("$.name").value("Solar Roof Phase 2"))
                .andExpect(jsonPath("$.goal").value(3000.00))
                .andExpect(jsonPath("$.description").value("Green energy"))
                .andExpect(jsonPath("$.creatorId").value(creator.getId().toString()));
    }
}
