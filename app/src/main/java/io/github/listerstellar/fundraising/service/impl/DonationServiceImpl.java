package io.github.listerstellar.fundraising.service.impl;

import io.github.listerstellar.fundraising.dto.DonationPatchRequestDto;
import io.github.listerstellar.fundraising.dto.DonationRequestDto;
import io.github.listerstellar.fundraising.dto.DonationResponseDto;
import io.github.listerstellar.fundraising.dto.TopDonorDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Donation;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.exception.EntityNotFoundException;
import io.github.listerstellar.fundraising.mapper.DonationMapper;
import io.github.listerstellar.fundraising.repository.DonationRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.CustomerService;
import io.github.listerstellar.fundraising.service.DonationService;
import io.github.listerstellar.fundraising.service.FundraisingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class DonationServiceImpl implements DonationService {

    private final DonationRepository donationRepository;
    private final DonationMapper donationMapper;
    private final CustomerService customerService;
    private final FundraisingService fundraisingService;
    private final CurrentUserProvider currentUserProvider;

    @Override
    @Transactional(readOnly = true)
    public List<DonationResponseDto> getDonations() {
        return donationRepository.findAll().stream()
                .map(donationMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationResponseDto> getDonationsByCustomerId(UUID customerId) {
        return donationRepository.findAllByCustomerId(customerId).stream()
                .map(donationMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationResponseDto> getDonationsByFundraisingId(UUID fundraisingId) {
        return donationRepository.findAllByFundraisingId(fundraisingId).stream()
                .map(donationMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationResponseDto> getDonationsByCustomerIdAndFundraisingId(UUID customerId, UUID fundraisingId) {
        return donationRepository.findAllByCustomerIdAndFundraisingId(customerId, fundraisingId).stream()
                .map(donationMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Donation getDonationEntityById(UUID donationId) {
        return donationRepository.findById(donationId)
                .orElseThrow(() -> new EntityNotFoundException("Donation", donationId.toString()));
    }

    @Override
    @Transactional(readOnly = true)
    public DonationResponseDto getDonationById(UUID donationId) {
        return donationMapper.toDto(getDonationEntityById(donationId));
    }

    @Override
    public DonationResponseDto createDonation(DonationRequestDto donationRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        UUID effectiveCustomerId = donationRequestDto.customerId() != null
                ? donationRequestDto.customerId()
                : actor.id();

        if (!actor.isAdmin() && !effectiveCustomerId.equals(actor.id())) {
            throw new AccessDeniedException("You can only create donations on your own behalf");
        }

        Customer customer = customerService.getCustomerEntityById(effectiveCustomerId);
        Fundraising fundraising = fundraisingService.getFundraisingEntityById(donationRequestDto.fundraisingId());
        Donation donation = donationMapper.toEntity(donationRequestDto, customer, fundraising);
        // Flush immediately so Hibernate populates @CreationTimestamp donationDate before DTO mapping for 201 Created.
        return donationMapper.toDto(donationRepository.saveAndFlush(donation));
    }

    @Override
    public DonationResponseDto updateDonation(UUID donationId, DonationRequestDto donationRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Donation donation = getDonationEntityById(donationId);

        if (!actor.isAdmin() && !donation.getCustomer().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only modify your own donations");
        }

        UUID effectiveCustomerId = donationRequestDto.customerId() != null
                ? donationRequestDto.customerId()
                : donation.getCustomer().getId();

        if (!actor.isAdmin() && !effectiveCustomerId.equals(actor.id())) {
            throw new AccessDeniedException("Only admins can reassign donation ownership");
        }

        Customer customer = customerService.getCustomerEntityById(effectiveCustomerId);
        Fundraising fundraising = fundraisingService.getFundraisingEntityById(donationRequestDto.fundraisingId());

        donation.setCustomer(customer);
        donation.setFundraising(fundraising);
        donation.setAmount(donationRequestDto.amount());
        donation.setDescription(donationRequestDto.description());

        return donationMapper.toDto(donationRepository.save(donation));
    }

    @Override
    public DonationResponseDto partialUpdateDonation(UUID donationId, DonationPatchRequestDto donationPatchRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Donation donation = getDonationEntityById(donationId);

        if (!actor.isAdmin() && !donation.getCustomer().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only modify your own donations");
        }

        if (donationPatchRequestDto.customerId() != null) {
            if (!actor.isAdmin() && !donationPatchRequestDto.customerId().equals(actor.id())) {
                throw new AccessDeniedException("Only admins can reassign donation ownership");
            }
            Customer customer = customerService.getCustomerEntityById(donationPatchRequestDto.customerId());
            donation.setCustomer(customer);
        }
        if (donationPatchRequestDto.fundraisingId() != null) {
            Fundraising fundraising = fundraisingService.getFundraisingEntityById(donationPatchRequestDto.fundraisingId());
            donation.setFundraising(fundraising);
        }
        if (donationPatchRequestDto.amount() != null) donation.setAmount(donationPatchRequestDto.amount());
        if (donationPatchRequestDto.description() != null) donation.setDescription(donationPatchRequestDto.description());

        return donationMapper.toDto(donationRepository.save(donation));
    }

    @Override
    public void deleteDonation(UUID donationId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Donation donation = getDonationEntityById(donationId);

        if (!actor.isAdmin() && !donation.getCustomer().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only delete your own donations");
        }

        donationRepository.delete(donation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TopDonorDto> getTopDonorsByFundraisingId(UUID fundraisingId, int limit) {
        fundraisingService.getFundraisingEntityById(fundraisingId);
        return donationRepository.findTopDonorsByFundraisingId(fundraisingId, PageRequest.of(0, limit));
    }
}
