package io.github.listerstellar.fundraising.repository;

import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class CustomerRepositoryIntegrationTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private FundraisingRepository fundraisingRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Test
    @DisplayName("Check existsByUsername and existsByEmail")
    void testExistsByUsernameAndEmail() {
        Customer customer = Customer.builder()
                .username("uniqueuser")
                .email("user@mail.com")
                .passwordHash("test_hash")
                .firstName("Test")
                .lastName("User")
                .build();
        entityManager.persistAndFlush(customer);

        assertThat(customerRepository.existsByUsername("uniqueuser")).isTrue();
        assertThat(customerRepository.existsByUsername("nonexistent")).isFalse();

        assertThat(customerRepository.existsByEmail("user@mail.com")).isTrue();
        assertThat(customerRepository.existsByEmail("other@mail.com")).isFalse();
    }

    @Test
    @DisplayName("Find customer by username and email")
    void testFindByUsernameAndEmail() {
        Customer customer = Customer.builder()
                .username("findme")
                .email("findme@mail.com")
                .passwordHash("test_hash")
                .build();
        entityManager.persistAndFlush(customer);

        var byUsername = customerRepository.getCustomerByUsername("findme");
        assertThat(byUsername).isPresent();
        assertThat(byUsername.get().getEmail()).isEqualTo("findme@mail.com");

        var byEmail = customerRepository.getCustomerByEmail("findme@mail.com");
        assertThat(byEmail).isPresent();
        assertThat(byEmail.get().getUsername()).isEqualTo("findme");
    }

    @Test
    @DisplayName("Deleting Customer cascades to created fundraisings, donations, and clears favourites")
    void testDeleteCustomer_complexCascadeDeletion() {
        Customer customerA = entityManager.persistAndFlush(Customer.builder()
                .username("customer_a")
                .email("a@example.com")
                .passwordHash("test_hash")
                .build());

        Customer customerB = entityManager.persistAndFlush(Customer.builder()
                .username("customer_b")
                .email("b@example.com")
                .passwordHash("test_hash")
                .build());

        Fundraising fundraisingF = entityManager.persistAndFlush(Fundraising.builder()
                .name("Campaign F")
                .goal(new BigDecimal("1000.00"))
                .creator(customerA)
                .build());

        Fundraising fundraisingG = entityManager.persistAndFlush(Fundraising.builder()
                .name("Campaign G")
                .goal(new BigDecimal("2000.00"))
                .creator(customerB)
                .build());

        // Customer A favourites F and G; Customer B favourites F
        customerA.addFavouriteFundraising(fundraisingF);
        customerA.addFavouriteFundraising(fundraisingG);
        customerB.addFavouriteFundraising(fundraisingF);
        entityManager.persist(customerA);
        entityManager.persist(customerB);

        // D1: A donates to F; D2: B donates to F; D3: A donates to G
        Donation d1 = entityManager.persist(Donation.builder()
                .amount(new BigDecimal("50.00"))
                .customer(customerA)
                .fundraising(fundraisingF)
                .build());

        Donation d2 = entityManager.persist(Donation.builder()
                .amount(new BigDecimal("75.00"))
                .customer(customerB)
                .fundraising(fundraisingF)
                .build());

        Donation d3 = entityManager.persist(Donation.builder()
                .amount(new BigDecimal("125.00"))
                .customer(customerA)
                .fundraising(fundraisingG)
                .build());

        UUID aId = customerA.getId();
        UUID bId = customerB.getId();
        UUID fId = fundraisingF.getId();
        UUID gId = fundraisingG.getId();
        UUID d1Id = d1.getId();
        UUID d2Id = d2.getId();
        UUID d3Id = d3.getId();

        entityManager.flush();
        entityManager.clear();

        Customer loadedA = customerRepository.findById(aId).orElseThrow();
        customerRepository.delete(loadedA);
        entityManager.flush();
        entityManager.clear();

        assertThat(customerRepository.findById(aId)).isEmpty();
        assertThat(fundraisingRepository.findById(fId)).isEmpty();
        assertThat(donationRepository.findById(d1Id)).isEmpty();
        assertThat(donationRepository.findById(d2Id)).isEmpty();
        assertThat(donationRepository.findById(d3Id)).isEmpty();

        Customer reloadedB = customerRepository.findById(bId).orElseThrow();
        assertThat(fundraisingRepository.findById(gId)).isPresent();
        assertThat(reloadedB.getFavouriteFundraisings()).isEmpty();
    }
}
