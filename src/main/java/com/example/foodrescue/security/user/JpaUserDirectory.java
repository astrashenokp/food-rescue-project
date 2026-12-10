package com.example.foodrescue.security.user;

import com.example.foodrescue.security.UserDirectory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
class JpaUserDirectory implements UserDirectory {
    private final UserRepository users;

    JpaUserDirectory(UserRepository users) {
        this.users = users;
    }

    @Override
    public List<UUID> findEnabledUserIds(UUID profileId, Role role) {
        return profileId == null ? List.of() : users.findEnabledIds(profileId, AppRole.valueOf(role.name()));
    }
}
