package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.ReservationExpiredEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.example.foodrescue.volunteer.internal.VolunteerIncident.Type.TECHNICAL_NO_SHOW;

@Component
public class VolunteerIncidents {
    private final VolunteerIncidentRepository incidents;
    private final VolunteerRepository volunteers;
    private final ApplicationEventPublisher events;

    VolunteerIncidents(VolunteerIncidentRepository incidents, VolunteerRepository volunteers,
                       ApplicationEventPublisher events) {
        this.incidents = incidents;
        this.volunteers = volunteers;
        this.events = events;
    }

    public void recordExpiredReservation(FoodLot lot, Instant now) {
        UUID volunteerId = lot.getReservedByVolunteerId();
        Instant reservedUntil = lot.getReservedUntil();
        if (volunteerId == null || !reservedUntil.isAfter(lot.getPickupFrom())) {
            return;
        }
        // Serialize the monthly threshold with other incidents and with new reservations.
        VolunteerProfile volunteer = volunteers.findForUpdate(volunteerId).orElse(null);
        if (incidents.existsByLotIdAndVolunteerIdAndReservedUntilAndType(
                lot.getId(), volunteerId, reservedUntil, TECHNICAL_NO_SHOW)) {
            return;
        }

        UUID eventId = UUID.randomUUID();
        incidents.save(new VolunteerIncident(eventId, lot.getId(), volunteerId, reservedUntil, reservedUntil));
        if (volunteer != null) {
            volunteer.setNoShows(volunteer.getNoShows() + 1);
            YearMonth month = YearMonth.from(reservedUntil.atOffset(ZoneOffset.UTC));
            Instant start = month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            Instant end = month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            long count = incidents.countByVolunteerIdAndTypeAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
                    volunteerId, TECHNICAL_NO_SHOW, start, end);
            if (count == 3) {
                volunteer.suspendUntil(now.plus(7, ChronoUnit.DAYS));
            }
        }
        events.publishEvent(new ReservationExpiredEvent(eventId, lot.getId(), volunteerId, reservedUntil, reservedUntil));
    }
}
