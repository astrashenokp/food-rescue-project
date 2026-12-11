package com.example.foodrescue.security.user;

import com.example.foodrescue.common.ConflictException;
import com.example.foodrescue.security.VolunteerAccountRegistration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
class JpaVolunteerAccountRegistration implements VolunteerAccountRegistration {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    JpaVolunteerAccountRegistration(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void createAccount(String username, String password, UUID profileId) {
        if (users.existsByUsername(username)) {
            throw new ConflictException("Це ім’я користувача вже зайняте.");
        }
        users.saveAndFlush(new AppUser(UUID.randomUUID(), username, encoder.encode(password),
                AppRole.VOLUNTEER, profileId));
    }
}
