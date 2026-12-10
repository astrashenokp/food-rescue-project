package com.example.foodrescue.volunteer;

import com.example.foodrescue.volunteer.internal.VolunteerProfile;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record VolunteerResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        TransportType transportType,
        String activityZone,
        int responsibilityScore,
        boolean restricted,
        int completedDeliveries,
        int latePickups,
        int noShows,
        List<PreferredPointResponse> preferredPoints,
        Double centerLatitude,
        Double centerLongitude,
        Double radiusKm,
        VolunteerTier tier,
        Instant suspendedUntil,
        int onTimeTransitCount,
        int lateTransitCount,
        int failedTransitCount
) {
    public VolunteerResponse(UUID id, String fullName, String email, String phone,
                             TransportType transportType, String activityZone, int responsibilityScore,
                             boolean restricted, int completedDeliveries, int latePickups, int noShows,
                             List<PreferredPointResponse> preferredPoints) {
        this(id, fullName, email, phone, transportType, activityZone, responsibilityScore, restricted,
                completedDeliveries, latePickups, noShows, preferredPoints, null, null, null,
                null, null, 0, 0, 0);
    }

    public static VolunteerResponse from(VolunteerProfile profile) {
        List<PreferredPointResponse> points = profile.getPreferredPoints().stream()
                .map(p -> new PreferredPointResponse(p.getId(), p.getName()))
                .sorted(Comparator.comparing(PreferredPointResponse::name))
                .toList();

        return new VolunteerResponse(
                profile.getId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getPhone(),
                profile.getTransportType(),
                profile.getActivityZone(),
                profile.getResponsibilityScore(),
                profile.isRestricted(),
                profile.getCompletedDeliveries(),
                profile.getLatePickups(),
                profile.getNoShows(),
                points, profile.getCenterLatitude(), profile.getCenterLongitude(), profile.getRadiusKm(),
                profile.getTier(), profile.getSuspendedUntil(), profile.getOnTimeTransitCount(),
                profile.getLateTransitCount(), profile.getFailedTransitCount());
    }
}
