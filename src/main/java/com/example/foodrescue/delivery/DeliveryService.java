package com.example.foodrescue.delivery;

import com.example.foodrescue.common.LotResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.UUID;

public interface DeliveryService {

    @PreAuthorize("hasRole('COORDINATOR')")
    DestinationPointResponse createDestinationPoint(@NotNull @Valid DestinationPointRequest request);

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    List<DestinationPointResponse> getDestinationPoints();

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    DestinationPointResponse getDestinationPoint(UUID id);

    @PreAuthorize("hasRole('COORDINATOR')")
    DestinationPointResponse updateDestinationPoint(UUID id, DestinationPointRequest request);

    @PreAuthorize("hasRole('COORDINATOR')")
    void deleteDestinationPoint(UUID id);

    @PreAuthorize("hasRole('COORDINATOR')")
    List<LotResponse> getLotsForAssignment();

    @PreAuthorize("hasRole('COORDINATOR')")
    LotResponse assignDestination(UUID lotId, @NotNull @Valid DeliveryRequest request);

    @PreAuthorize("hasRole('COORDINATOR')")
    void releaseDestination(UUID lotId);

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    DestinationPointResponse getAssignedDestination(UUID lotId);

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    List<LotResponse> getReservedLots();

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    LotResponse getLotOverview(UUID lotId);

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    List<DeliveryResponse> getDeliveries();

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    DeliveryResponse getDelivery(UUID lotId);

    @PreAuthorize("hasRole('DONOR')")
    DeliveryResponse pickup(UUID lotId, PickupRequest request);

    @PreAuthorize("hasRole('VOLUNTEER')")
    DeliveryResponse deliver(UUID lotId, DeliveryRequest request);

    @PreAuthorize("hasRole('COORDINATOR')")
    DeliveryResponse confirm(UUID lotId, ConfirmationRequest request);

    @PreAuthorize("hasRole('VOLUNTEER')")
    ConfirmationCodeResponse getConfirmationCode(UUID lotId);

    @PreAuthorize("hasRole('ADMIN')")
    void resetConfirmationCode(UUID lotId);

    int failStaleDeliveries();

    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    List<StatusHistoryResponse> getHistory(UUID lotId);
}
