package io.github.listerstellar.fundraising.service.impl;

import io.github.listerstellar.fundraising.dto.CustomerResponseDto;
import io.github.listerstellar.fundraising.dto.FundraisingResponseDto;
import io.github.listerstellar.fundraising.entity.Customer;
import io.github.listerstellar.fundraising.entity.Fundraising;
import io.github.listerstellar.fundraising.mapper.CustomerMapper;
import io.github.listerstellar.fundraising.mapper.FundraisingMapper;
import io.github.listerstellar.fundraising.security.AuthenticatedUser;
import io.github.listerstellar.fundraising.security.CurrentUserProvider;
import io.github.listerstellar.fundraising.service.CustomerService;
import io.github.listerstellar.fundraising.service.FavouriteService;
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
public class FavouriteServiceImpl implements FavouriteService {

    private final CustomerService customerService;
    private final CustomerMapper customerMapper;
    private final FundraisingService fundraisingService;
    private final FundraisingMapper fundraisingMapper;
    private final CurrentUserProvider currentUserProvider;

    @Override
    @Transactional(readOnly = true)
    public List<FundraisingResponseDto> getFavouriteFundraisingsByCustomerId(UUID customerId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only view your own favourites");
        }

        Customer customer = customerService.getCustomerEntityById(customerId);
        return customer.getFavouriteFundraisings().stream()
                .map(fundraisingMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerResponseDto> getFavouredByCustomersByFundraisingId(UUID fundraisingId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin()) {
            throw new AccessDeniedException("Only admins can view customers who favourited a campaign");
        }

        Fundraising fundraising = fundraisingService.getFundraisingEntityById(fundraisingId);
        return fundraising.getFavouredByCustomers().stream()
                .map(customerMapper::toDto)
                .toList();
    }

    @Override
    public void addFavourite(UUID customerId, UUID fundraisingId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only modify your own favourites");
        }

        Customer customer = customerService.getCustomerEntityById(customerId);
        Fundraising fundraising = fundraisingService.getFundraisingEntityById(fundraisingId);
        customer.addFavouriteFundraising(fundraising);
    }

    @Override
    public void removeFavourite(UUID customerId, UUID fundraisingId) {
        AuthenticatedUser actor = currentUserProvider.requireCurrentUser();
        if (!actor.isAdmin() && !actor.id().equals(customerId)) {
            throw new AccessDeniedException("You can only modify your own favourites");
        }

        Customer customer = customerService.getCustomerEntityById(customerId);
        Fundraising fundraising = fundraisingService.getFundraisingEntityById(fundraisingId);
        customer.removeFavouriteFundraising(fundraising);
    }
}
