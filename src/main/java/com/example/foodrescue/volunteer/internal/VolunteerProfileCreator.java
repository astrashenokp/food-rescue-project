package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.volunteer.VolunteerRequest;
import com.example.foodrescue.volunteer.internal.exception.DuplicateVolunteerException;
import org.springframework.stereotype.Component;

@Component
public class VolunteerProfileCreator {
    private final VolunteerRepository volunteers;

    public VolunteerProfileCreator(VolunteerRepository volunteers) {
        this.volunteers = volunteers;
    }

    VolunteerProfile create(VolunteerRequest request) {
        if (volunteers.existsByEmail(request.email())) {
            throw new DuplicateVolunteerException(request.email());
        }
        return volunteers.save(VolunteerProfile.fromRequest(request));
    }
}
