package io.github.listerstellar.fundraising.controller;

import io.github.listerstellar.fundraising.entity.Customer;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "springdoc.api-docs.path=/api-docs")
class SpaForwardControllerSystemTest {

    @Autowired
    private MockMvc mockMvc;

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

    @BeforeEach
    void setUp() {
        donationRepository.deleteAll();
        fundraisingRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("Anonymous GET requests to static frontend assets return 200 OK")
    void testStaticFrontendAssetsArePublic() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/css/styles.css")).andExpect(status().isOk());
        mockMvc.perform(get("/js/app.js")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Anonymous GET requests to explicit SPA routes forward to /index.html")
    void testSpaClientRoutesForwardToIndex() throws Exception {
        String[] spaRoutes = {
                "/campaigns",
                "/campaigns/11111111-1111-1111-1111-111111111111",
                "/donations",
                "/favourites",
                "/profile",
                "/admin",
                "/login",
                "/register"
        };

        for (String route : spaRoutes) {
            mockMvc.perform(get(route))
                    .andExpect(status().isOk())
                    .andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    @DisplayName("OpenAPI /api-docs excludes hidden SPA routes")
    void testApiDocsExcludesSpaRoutes() throws Exception {
        MvcResult result = mockMvc.perform(get("/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("/campaigns")
                .doesNotContain("/profile");
    }

    @Test
    @DisplayName("Unknown /api/does-not-exist returns 401 for anonymous and 404 ProblemDetail for authenticated user")
    void testUnknownApiRouteSecurityAndProblemDetail() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        Customer user = customerRepository.save(Customer.builder()
                .username("spa_test_user")
                .email("spa_test_user@example.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.USER)
                .build());
        String bearer = "Bearer " + jwtService.generateToken(user);

        mockMvc.perform(get("/api/does-not-exist")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }
}
