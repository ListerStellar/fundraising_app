package io.github.listerstellar.fundraising.service;

import io.github.listerstellar.fundraising.dto.DonationPatchRequestDto;
import io.github.listerstellar.fundraising.dto.DonationRequestDto;
import io.github.listerstellar.fundraising.dto.DonationResponseDto;
import io.github.listerstellar.fundraising.dto.TopDonorDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.exception.EntityNotFoundException;
import io.github.listerstellar.fundraising.mapper.DonationMapper;
import io.github.listerstellar.fundraising.repository.DonationRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.impl.DonationServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DonationServiceImplTest {

    @Mock
    private DonationRepository donationRepository;

    @Mock
    private DonationMapper donationMapper;

    @Mock
    private CustomerService customerService;

    @Mock
    private FundraisingService fundraisingService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private DonationServiceImpl donationService;

    @Test
    @DisplayName("createDonation defaults customerId from authenticated user when omitted")
    void createDonation_success() {
        UUID customerId = UUID.randomUUID();
        UUID fundraisingId = UUID.randomUUID();
        Customer customer = Customer.builder().id(customerId).build();
        Fundraising fundraising = Fundraising.builder().id(fundraisingId).build();

        DonationRequestDto requestDto = new DonationRequestDto(new BigDecimal("100.00"), "Support", null, fundraisingId);
        Donation entity = Donation.builder().id(UUID.randomUUID()).amount(new BigDecimal("100.00")).customer(customer).fundraising(fundraising).build();
        DonationResponseDto responseDto = new DonationResponseDto(entity.getId(), new BigDecimal("100.00"), Instant.now(), "Support", customerId, "donor", fundraisingId);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(customerId, "donor", Role.USER));
        when(customerService.getCustomerEntityById(customerId)).thenReturn(customer);
        when(fundraisingService.getFundraisingEntityById(fundraisingId)).thenReturn(fundraising);
        when(donationMapper.toEntity(requestDto, customer, fundraising)).thenReturn(entity);
        when(donationRepository.saveAndFlush(entity)).thenReturn(entity);
        when(donationMapper.toDto(entity)).thenReturn(responseDto);

        DonationResponseDto result = donationService.createDonation(requestDto);

        assertThat(result).isNotNull();
        assertThat(result.amount()).isEqualTo(new BigDecimal("100.00"));
        verify(donationRepository).saveAndFlush(entity);
    }

    @Test
    @DisplayName("createDonation throws AccessDeniedException when USER specifies foreign customerId")
    void createDonation_foreignCustomer_throwsAccessDenied() {
        UUID userId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        DonationRequestDto requestDto = new DonationRequestDto(new BigDecimal("50.00"), "Hi", otherId, UUID.randomUUID());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(userId, "donor", Role.USER));

        assertThatThrownBy(() -> donationService.createDonation(requestDto))
                .isInstanceOf(AccessDeniedException.class);
        verify(donationRepository, never()).save(any());
    }

    @Test
    @DisplayName("getDonationsByCustomerId returns list filtered by customer")
    void getDonationsByCustomerId_returnsList() {
        UUID customerId = UUID.randomUUID();
        Donation donation = Donation.builder().id(UUID.randomUUID()).build();
        DonationResponseDto responseDto = new DonationResponseDto(donation.getId(), new BigDecimal("50.00"), Instant.now(), "Good luck", customerId, "donor", UUID.randomUUID());

        when(donationRepository.findAllByCustomerId(customerId)).thenReturn(List.of(donation));
        when(donationMapper.toDto(donation)).thenReturn(responseDto);

        List<DonationResponseDto> result = donationService.getDonationsByCustomerId(customerId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().customerId()).isEqualTo(customerId);
    }

    @Test
    @DisplayName("partialUpdateDonation updates only provided fields for owner")
    void partialUpdateDonation_success() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID fundraisingId = UUID.randomUUID();
        Donation existing = Donation.builder()
                .id(id)
                .amount(new BigDecimal("50.00"))
                .description("Old Desc")
                .customer(Customer.builder().id(customerId).build())
                .fundraising(Fundraising.builder().id(fundraisingId).build())
                .build();

        DonationPatchRequestDto patchDto = new DonationPatchRequestDto(new BigDecimal("75.00"), "Updated Desc", null, null);
        DonationResponseDto responseDto = new DonationResponseDto(id, new BigDecimal("75.00"), Instant.now(), "Updated Desc", customerId, "donor", fundraisingId);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(customerId, "donor", Role.USER));
        when(donationRepository.findById(id)).thenReturn(Optional.of(existing));
        when(donationRepository.save(existing)).thenReturn(existing);
        when(donationMapper.toDto(existing)).thenReturn(responseDto);

        DonationResponseDto result = donationService.partialUpdateDonation(id, patchDto);

        assertThat(result.amount()).isEqualTo(new BigDecimal("75.00"));
        assertThat(result.description()).isEqualTo("Updated Desc");
        verify(donationRepository).save(existing);
    }

    @Test
    @DisplayName("deleteDonation deletes entity when owner calls")
    void deleteDonation_success() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Donation existing = Donation.builder().id(id).customer(Customer.builder().id(customerId).build()).build();

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(customerId, "donor", Role.USER));
        when(donationRepository.findById(id)).thenReturn(Optional.of(existing));

        donationService.deleteDonation(id);

        verify(donationRepository).delete(existing);
    }

    @Test
    @DisplayName("deleteDonation throws AccessDeniedException when USER tries to delete another user's donation")
    void deleteDonation_otherUser_throwsAccessDenied() {
        UUID id = UUID.randomUUID();
        Donation existing = Donation.builder().id(id).customer(Customer.builder().id(UUID.randomUUID()).build()).build();

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "intruder", Role.USER));
        when(donationRepository.findById(id)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> donationService.deleteDonation(id))
                .isInstanceOf(AccessDeniedException.class);
        verify(donationRepository, never()).delete(any());
    }

    @Test
    @DisplayName("deleteDonation throws EntityNotFoundException when donation does not exist")
    void deleteDonation_notFound_throwsException() {
        UUID id = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "admin", Role.ADMIN));
        when(donationRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> donationService.deleteDonation(id))
                .isInstanceOf(EntityNotFoundException.class);

        verify(donationRepository, never()).delete(any());
    }

    @Test
    @DisplayName("getTopDonorsByFundraisingId returns ranked list from donation repository")
    void getTopDonorsByFundraisingId_success() {
        UUID campaignId = UUID.randomUUID();
        TopDonorDto topDonor = new TopDonorDto(UUID.randomUUID(), "donor1", "Alice", "Smith", new BigDecimal("500.00"));

        when(fundraisingService.getFundraisingEntityById(campaignId)).thenReturn(Fundraising.builder().id(campaignId).build());
        when(donationRepository.findTopDonorsByFundraisingId(eq(campaignId), any(PageRequest.class)))
                .thenReturn(List.of(topDonor));

        List<TopDonorDto> result = donationService.getTopDonorsByFundraisingId(campaignId, 5);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().totalDonated()).isEqualTo(new BigDecimal("500.00"));
    }
}
