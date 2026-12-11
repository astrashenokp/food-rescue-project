package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.delivery.DestinationPoint;
import com.example.foodrescue.volunteer.TransportType;
import com.example.foodrescue.volunteer.VolunteerTier;
import com.example.foodrescue.volunteer.VolunteerRequest;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "volunteers")
public class VolunteerProfile {

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, length = 15)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransportType transportType;

    @Column(nullable = false, length = 100)
    private String activityZone;

    @Column(nullable = false)
    private int completedDeliveries;

    @Column(nullable = false)
    private int latePickups;

    @Column(nullable = false)
    private int noShows;

    private Double centerLatitude;
    private Double centerLongitude;
    private Double radiusKm;
    private Instant suspendedUntil;
    private Integer disputedDeliveries;
    private Integer onTimeTransitCount;
    private Integer lateTransitCount;
    private Integer failedTransitCount;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "volunteer_points",
            joinColumns = @JoinColumn(name = "volunteer_id"),
            inverseJoinColumns = @JoinColumn(name = "point_id"))
    private Set<DestinationPoint> preferredPoints = new HashSet<>();

    protected VolunteerProfile() {
    }

    public VolunteerProfile(UUID id) {
        this.id = id;
    }

    static VolunteerProfile fromRequest(VolunteerRequest request) {
        VolunteerProfile profile = new VolunteerProfile(UUID.randomUUID());
        profile.applyRequest(request);
        return profile;
    }

    void applyRequest(VolunteerRequest request) {
        setFullName(request.fullName());
        setEmail(request.email());
        setPhone(request.phone());
        setTransportType(request.transportType());
        setActivityZone(request.activityZone());
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public String getActivityZone() {
        return activityZone;
    }

    public void setActivityZone(String activityZone) {
        this.activityZone = activityZone;
    }

    public int getCompletedDeliveries() {
        return completedDeliveries;
    }

    public int getLatePickups() {
        return latePickups;
    }

    public int getNoShows() {
        return noShows;
    }

    public void setNoShows(int noShows) {
        this.noShows = noShows;
    }

    public Set<DestinationPoint> getPreferredPoints() {
        return preferredPoints;
    }

    public Double getCenterLatitude() {
        return centerLatitude;
    }

    public Double getCenterLongitude() {
        return centerLongitude;
    }

    public Double getRadiusKm() {
        return radiusKm;
    }

    public void setSearchArea(Double latitude, Double longitude, Double radiusKm) {
        this.centerLatitude = latitude;
        this.centerLongitude = longitude;
        this.radiusKm = radiusKm;
    }

    public Instant getSuspendedUntil() {
        return suspendedUntil;
    }

    public boolean isSuspendedAt(Instant time) {
        return suspendedUntil != null && time.isBefore(suspendedUntil);
    }

    public void suspendUntil(Instant until) {
        if (suspendedUntil == null || suspendedUntil.isBefore(until)) {
            suspendedUntil = until;
        }
    }

    public int getDisputedDeliveries() {
        return disputedDeliveries == null ? 0 : disputedDeliveries;
    }

    public int getOnTimeTransitCount() {
        return onTimeTransitCount == null ? 0 : onTimeTransitCount;
    }

    public int getLateTransitCount() {
        return lateTransitCount == null ? 0 : lateTransitCount;
    }

    public int getFailedTransitCount() {
        return failedTransitCount == null ? 0 : failedTransitCount;
    }

    void recordDeliveredTransit(boolean late) {
        if (late) {
            lateTransitCount = getLateTransitCount() + 1;
        } else {
            onTimeTransitCount = getOnTimeTransitCount() + 1;
        }
    }

    void recordLatePickup() {
        latePickups++;
    }

    void recordFailedTransit() {
        failedTransitCount = getFailedTransitCount() + 1;
    }

    public int getResponsibilityScore() {
        int total = completedDeliveries + noShows + getDisputedDeliveries();
        double successPercentage = (total == 0) ? 100.0 : (double) completedDeliveries / total * 100;
        double score = successPercentage - 2.0 * latePickups - 10.0 * (noShows + getDisputedDeliveries());
        double existingScore = (double) Math.round(Math.clamp(score, 0, 100));
        double transitAdjustment = getOnTimeTransitCount() - 5.0 * getLateTransitCount()
                - 5.0 * getFailedTransitCount();
        return (int) Math.clamp(existingScore + transitAdjustment, 0, 100);
    }

    public VolunteerTier getTier() {
        if (isRestricted()) {
            return VolunteerTier.RESTRICTED;
        }
        if (completedDeliveries > 0 && getResponsibilityScore() > 90) {
            return VolunteerTier.TRUSTED;
        }
        return VolunteerTier.STANDARD;
    }

    public boolean isRestricted() {
        if (noShows > 3) {
            return true;
        }
        int total = completedDeliveries + noShows + getDisputedDeliveries() + getFailedTransitCount();
        return total > 0 && (double) latePickups / total > 0.15;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof VolunteerProfile other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
