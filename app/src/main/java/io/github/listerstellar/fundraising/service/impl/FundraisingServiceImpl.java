package io.github.listerstellar.fundraising.service.impl;

import io.github.listerstellar.fundraising.dto.FundraisingPatchRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingResponseDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.exception.EntityNotFoundException;
import io.github.listerstellar.fundraising.mapper.FundraisingMapper;
import io.github.listerstellar.fundraising.repository.FundraisingRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.CustomerService;
import io.github.listerstellar.fundraising.service.FundraisingService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class FundraisingServiceImpl implements FundraisingService {

    private final FundraisingRepository fundraisingRepository;
    private final FundraisingMapper fundraisingMapper;
    private final CustomerService customerService;
    private final CurrentUserProvider currentUserProvider;

    @Override
    @Transactional(readOnly = true)
    public List<FundraisingResponseDto> getFundraisings() {
        return fundraisingRepository.findAll().stream()
                .map(fundraisingMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Fundraising getFundraisingEntityById(UUID fundraisingId) {
        return fundraisingRepository.findById(fundraisingId)
                .orElseThrow(() -> new EntityNotFoundException("Fundraising", fundraisingId.toString()));
    }

    @Override
    @Transactional(readOnly = true)
    public FundraisingResponseDto getFundraisingById(UUID fundraisingId) {
        return fundraisingMapper.toDto(getFundraisingEntityById(fundraisingId));
    }

    @Override
    public FundraisingResponseDto createFundraising(FundraisingRequestDto fundraisingRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        UUID effectiveCreatorId = fundraisingRequestDto.creatorId() != null
                ? fundraisingRequestDto.creatorId()
                : actor.id();

        if (!actor.isAdmin() && !effectiveCreatorId.equals(actor.id())) {
            throw new AccessDeniedException("You can only create fundraising campaigns on your own behalf");
        }

        Customer customer = customerService.getCustomerEntityById(effectiveCreatorId);
        Fundraising fundraising = fundraisingMapper.toEntity(fundraisingRequestDto, customer);
        return fundraisingMapper.toDto(fundraisingRepository.save(fundraising));
    }

    @Override
    public FundraisingResponseDto updateFundraising(UUID fundraisingId, FundraisingRequestDto fundraisingRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Fundraising fundraising = getFundraisingEntityById(fundraisingId);

        if (!actor.isAdmin() && !fundraising.getCreator().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only modify your own fundraising campaigns");
        }

        UUID effectiveCreatorId = fundraisingRequestDto.creatorId() != null
                ? fundraisingRequestDto.creatorId()
                : fundraising.getCreator().getId();

        if (!actor.isAdmin() && !effectiveCreatorId.equals(actor.id())) {
            throw new AccessDeniedException("Only admins can reassign campaign ownership");
        }

        Customer customer = customerService.getCustomerEntityById(effectiveCreatorId);
        fundraising.setCreator(customer);
        fundraising.setName(fundraisingRequestDto.name());
        fundraising.setGoal(fundraisingRequestDto.goal());
        fundraising.setDescription(fundraisingRequestDto.description());

        return fundraisingMapper.toDto(fundraisingRepository.save(fundraising));
    }

    @Override
    public FundraisingResponseDto partialUpdateFundraising(UUID fundraisingId, FundraisingPatchRequestDto fundraisingPatchRequestDto) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Fundraising fundraising = getFundraisingEntityById(fundraisingId);

        if (!actor.isAdmin() && !fundraising.getCreator().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only modify your own fundraising campaigns");
        }

        if (fundraisingPatchRequestDto.creatorId() != null) {
            if (!actor.isAdmin() && !fundraisingPatchRequestDto.creatorId().equals(actor.id())) {
                throw new AccessDeniedException("Only admins can reassign campaign ownership");
            }
            Customer customer = customerService.getCustomerEntityById(fundraisingPatchRequestDto.creatorId());
            fundraising.setCreator(customer);
        }
        if (fundraisingPatchRequestDto.name() != null) fundraising.setName(fundraisingPatchRequestDto.name());
        if (fundraisingPatchRequestDto.goal() != null) fundraising.setGoal(fundraisingPatchRequestDto.goal());
        if (fundraisingPatchRequestDto.description() != null) fundraising.setDescription(fundraisingPatchRequestDto.description());

        return fundraisingMapper.toDto(fundraisingRepository.save(fundraising));
    }

    @Override
    public void deleteFundraisingById(UUID fundraisingId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        Fundraising fundraising = getFundraisingEntityById(fundraisingId);

        if (!actor.isAdmin() && !fundraising.getCreator().getId().equals(actor.id())) {
            throw new AccessDeniedException("You can only delete your own fundraising campaigns");
        }

        fundraisingRepository.delete(fundraising);
    }
}
