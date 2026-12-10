package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.delivery.DeliveryFinishedEvent;
import com.example.foodrescue.delivery.DeliveryOutcome;
import com.example.foodrescue.volunteer.VolunteerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class VolunteerStatsListenerTest {

    @Mock
    private VolunteerService volunteerService;
    @Mock
    private VolunteerRepository volunteers;
    @Mock
    private VolunteerDeliveryFactRepository facts;

    @Test
    void on_confirmedEvent_passesDataToService() {
        UUID volunteerId = UUID.randomUUID();
        DeliveryFinishedEvent event = new DeliveryFinishedEvent(
                UUID.randomUUID(), UUID.randomUUID(), volunteerId, DeliveryOutcome.CONFIRMED, false);

        given(volunteers.findForUpdate(volunteerId)).willReturn(Optional.of(new VolunteerProfile(volunteerId)));
        new VolunteerStatsListener(volunteerService, volunteers, facts, Duration.ofHours(6)).on(event);

        verify(volunteerService).recordOutcome(volunteerId, DeliveryOutcome.CONFIRMED, false);
        verifyNoMoreInteractions(volunteerService);
    }

    @Test
    void on_disputedEventWithLatePickup_passesAllDataToService() {
        UUID volunteerId = UUID.randomUUID();
        DeliveryFinishedEvent event = new DeliveryFinishedEvent(
                UUID.randomUUID(), UUID.randomUUID(), volunteerId, DeliveryOutcome.DISPUTED, true);

        given(volunteers.findForUpdate(volunteerId)).willReturn(Optional.of(new VolunteerProfile(volunteerId)));
        new VolunteerStatsListener(volunteerService, volunteers, facts, Duration.ofHours(6)).on(event);

        verify(volunteerService).recordOutcome(volunteerId, DeliveryOutcome.DISPUTED, true);
        verifyNoMoreInteractions(volunteerService);
    }
}
