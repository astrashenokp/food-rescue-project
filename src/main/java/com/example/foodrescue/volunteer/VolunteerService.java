package com.example.foodrescue.volunteer;

import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.delivery.DeliveryOutcome;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.UUID;

public interface VolunteerService {

    @PreAuthorize("hasAnyRole('COORDINATOR', 'ADMIN')")
    VolunteerResponse create(VolunteerRequest request);

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    VolunteerResponse getById(UUID id);

    @PreAuthorize("hasAnyRole('COORDINATOR', 'ADMIN')")
    List<VolunteerResponse> getAll();

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    VolunteerResponse update(UUID id, VolunteerRequest request);

    @PreAuthorize("hasAnyRole('COORDINATOR', 'ADMIN')")
    void delete(UUID id);

    @PreAuthorize("hasRole('VOLUNTEER')")
    VolunteerResponse getOwnProfile();

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    VolunteerResponse updateSettings(UUID id, @NotNull @Valid VolunteerSettings settings);

    @PreAuthorize("hasRole('VOLUNTEER')")
    void reserve(@NotNull(message = "Ідентифікатор лота обов'язковий") UUID lotId);

    @PreAuthorize("hasRole('VOLUNTEER')")
    void cancelReservation(UUID lotId);

    int releaseOverdueReservations();

    @PreAuthorize("hasRole('VOLUNTEER')")
    List<LotResponse> getAvailableLots();

    @PreAuthorize("hasRole('VOLUNTEER')")
    List<AvailableLotResponse> searchAvailableLots();

    @PreAuthorize("hasRole('VOLUNTEER')")
    List<LotResponse> getReservations();

    void recordOutcome(UUID volunteerId, DeliveryOutcome outcome, boolean latePickup);

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    PreferredPointResponse addPreferredPoint(UUID volunteerId, UUID pointId);

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    void removePreferredPoint(UUID volunteerId, UUID pointId);

    @PreAuthorize("hasAnyRole('VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    List<PreferredPointResponse> getPreferredPoints(UUID volunteerId);
}
