package com.example.foodrescue.delivery;

import java.util.UUID;

public record CriticalVolunteer(UUID volunteerId, long technicalNoShows) {
}
