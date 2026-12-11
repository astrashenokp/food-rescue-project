package com.example.foodrescue.security;

import java.util.UUID;

public interface VolunteerAccountRegistration {
    void createAccount(String username, String password, UUID profileId);
}
