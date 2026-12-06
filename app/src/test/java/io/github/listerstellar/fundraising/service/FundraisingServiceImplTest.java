package io.github.listerstellar.fundraising.service;

import io.github.listerstellar.fundraising.dto.FundraisingPatchRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingRequestDto;
import io.github.listerstellar.fundraising.dto.FundraisingResponseDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.entity.Role;
import io.github.listerstellar.fundraising.exception.EntityNotFoundException;
import io.github.listerstellar.fundraising.mapper.FundraisingMapper;
import io.github.listerstellar.fundraising.repository.FundraisingRepository;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.impl.FundraisingServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FundraisingServiceImplTest {

    @Mock
    private FundraisingRepository fundraisingRepository;

    @Mock
    private FundraisingMapper fundraisingMapper;

    @Mock
    private CustomerService customerService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private FundraisingServiceImpl fundraisingService;

    @Test
    @DisplayName("createFundraising defaults creatorId to authenticated user when omitted")
    void createFundraising_defaultsCreatorFromAuth_success() {
        UUID creatorId = UUID.randomUUID();
        Customer creator = Customer.builder().id(creatorId).username("creator").role(Role.USER).build();
        FundraisingRequestDto requestDto = new FundraisingRequestDto("Campaign", new BigDecimal("1000.00"), "Description", null);

        Fundraising entity = Fundraising.builder().id(UUID.randomUUID()).name("Campaign").goal(new BigDecimal("1000.00")).creator(creator).build();
        FundraisingResponseDto responseDto = new FundraisingResponseDto(entity.getId(), "Campaign", new BigDecimal("1000.00"), "Description", creatorId, "creator", Set.of());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(creatorId, "creator", Role.USER));
        when(customerService.getCustomerEntityById(creatorId)).thenReturn(creator);
        when(fundraisingMapper.toEntity(requestDto, creator)).thenReturn(entity);
        when(fundraisingRepository.save(entity)).thenReturn(entity);
        when(fundraisingMapper.toDto(entity)).thenReturn(responseDto);

        FundraisingResponseDto result = fundraisingService.createFundraising(requestDto);

        assertThat(result).isNotNull();
        assertThat(result.name()).isEqualTo("Campaign");
        verify(fundraisingRepository).save(entity);
    }

    @Test
    @DisplayName("createFundraising throws AccessDeniedException when USER specifies foreign creatorId")
    void createFundraising_foreignCreatorAsUser_throwsAccessDenied() {
        UUID userId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        FundraisingRequestDto requestDto = new FundraisingRequestDto("Campaign", new BigDecimal("1000.00"), "Desc", otherId);

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(userId, "user", Role.USER));

        assertThatThrownBy(() -> fundraisingService.createFundraising(requestDto))
                .isInstanceOf(AccessDeniedException.class);
        verify(fundraisingRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateFundraising updates name and goal properly for owner")
    void updateFundraising_updatesGoalCorrectly() {
        UUID id = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        Customer creator = Customer.builder().id(creatorId).build();
        Fundraising existing = Fundraising.builder().id(id).name("Old Name").goal(new BigDecimal("500.00")).creator(creator).build();

        BigDecimal newGoal = new BigDecimal("2500.00");
        FundraisingRequestDto updateDto = new FundraisingRequestDto("New Name", newGoal, "New Desc", creatorId);
        FundraisingResponseDto responseDto = new FundraisingResponseDto(id, "New Name", newGoal, "New Desc", creatorId, "creator", Collections.emptySet());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(creatorId, "creator", Role.USER));
        when(fundraisingRepository.findById(id)).thenReturn(Optional.of(existing));
        when(customerService.getCustomerEntityById(creatorId)).thenReturn(creator);
        when(fundraisingRepository.save(existing)).thenReturn(existing);
        when(fundraisingMapper.toDto(existing)).thenReturn(responseDto);

        FundraisingResponseDto result = fundraisingService.updateFundraising(id, updateDto);

        assertThat(result.goal()).isEqualTo(newGoal);
        assertThat(existing.getGoal()).isEqualTo(newGoal);
    }

    @Test
    @DisplayName("getFundraisingById throws EntityNotFoundException when campaign does not exist")
    void getFundraisingById_notFound_throwsException() {
        UUID campaignId = UUID.randomUUID();
        when(fundraisingRepository.findById(campaignId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fundraisingService.getFundraisingById(campaignId))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("partialUpdateFundraising updates only provided fields for owner")
    void partialUpdateFundraising_success() {
        UUID id = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        Customer creator = Customer.builder().id(creatorId).build();
        Fundraising existing = Fundraising.builder()
                .id(id)
                .name("Old Name")
                .goal(new BigDecimal("500.00"))
                .description("Old Desc")
                .creator(creator)
                .build();

        FundraisingPatchRequestDto patchDto = new FundraisingPatchRequestDto("Updated Name", new BigDecimal("1500.00"), null, null);
        FundraisingResponseDto responseDto = new FundraisingResponseDto(id, "Updated Name", new BigDecimal("1500.00"), "Old Desc", creatorId, "creator", Collections.emptySet());

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(creatorId, "creator", Role.USER));
        when(fundraisingRepository.findById(id)).thenReturn(Optional.of(existing));
        when(fundraisingRepository.save(existing)).thenReturn(existing);
        when(fundraisingMapper.toDto(existing)).thenReturn(responseDto);

        FundraisingResponseDto result = fundraisingService.partialUpdateFundraising(id, patchDto);

        assertThat(result.name()).isEqualTo("Updated Name");
        assertThat(result.goal()).isEqualTo(new BigDecimal("1500.00"));
        assertThat(existing.getDescription()).isEqualTo("Old Desc");
        verify(fundraisingRepository).save(existing);
    }

    @Test
    @DisplayName("deleteFundraisingById deletes entity when owner calls")
    void deleteFundraisingById_success() {
        UUID id = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        Fundraising existing = Fundraising.builder().id(id).name("Campaign").creator(Customer.builder().id(creatorId).build()).build();

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(creatorId, "creator", Role.USER));
        when(fundraisingRepository.findById(id)).thenReturn(Optional.of(existing));

        fundraisingService.deleteFundraisingById(id);

        verify(fundraisingRepository).delete(existing);
    }

    @Test
    @DisplayName("deleteFundraisingById throws AccessDeniedException when USER tries to delete another user's campaign")
    void deleteFundraisingById_otherUser_throwsAccessDenied() {
        UUID id = UUID.randomUUID();
        Fundraising existing = Fundraising.builder().id(id).name("Campaign").creator(Customer.builder().id(UUID.randomUUID()).build()).build();

        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "intruder", Role.USER));
        when(fundraisingRepository.findById(id)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> fundraisingService.deleteFundraisingById(id))
                .isInstanceOf(AccessDeniedException.class);
        verify(fundraisingRepository, never()).delete(any());
    }

    @Test
    @DisplayName("deleteFundraisingById throws EntityNotFoundException when campaign does not exist")
    void deleteFundraisingById_notFound_throwsException() {
        UUID id = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(new AuthenticatedUser(UUID.randomUUID(), "admin", Role.ADMIN));
        when(fundraisingRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fundraisingService.deleteFundraisingById(id))
                .isInstanceOf(EntityNotFoundException.class);

        verify(fundraisingRepository, never()).delete(any());
    }
}
