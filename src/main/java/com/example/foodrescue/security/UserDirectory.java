package com.example.foodrescue.security;

import java.util.List;
import java.util.UUID;

public interface UserDirectory {

    enum Role { DONOR, VOLUNTEER, COORDINATOR }

    List<UUID> findEnabledUserIds(UUID profileId, Role role);
}
