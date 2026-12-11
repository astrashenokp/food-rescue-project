package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.security.VolunteerAccountRegistration;
import com.example.foodrescue.volunteer.VolunteerRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VolunteerRegistrationService {
    private final VolunteerProfileCreator profiles;
    private final VolunteerAccountRegistration accounts;

    public VolunteerRegistrationService(VolunteerProfileCreator profiles, VolunteerAccountRegistration accounts) {
        this.profiles = profiles;
        this.accounts = accounts;
    }

    @Transactional
    @PreAuthorize("isAnonymous()")
    public void register(String username, String password, VolunteerRequest request) {
        VolunteerProfile profile = profiles.create(request);
        accounts.createAccount(username, password, profile.getId());
    }
}
