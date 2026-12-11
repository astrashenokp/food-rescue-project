package com.example.foodrescue.security.user;

import com.example.foodrescue.security.UserDirectory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
class JpaUserDirectory implements UserDirectory {
    private final UserRepository users;

    JpaUserDirectory(UserRepository users) {
        this.users = users;
    }

    @Override
    public Map<UUID, String> authorLabels(Collection<UUID> ids, UUID viewerId) {
        List<UUID> authors = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, String> labels = new HashMap<>();
        for (UUID id : authors) {
            labels.put(id, id.equals(viewerId) ? "Ви" : "Невідомий користувач");
        }
        for (AppUser user : users.findAllById(authors)) {
            labels.put(user.getId(), user.getId().equals(viewerId)
                    ? "Ви (" + user.getUsername() + ")" : user.getUsername());
        }
        return labels;
    }

    @Override
    public List<UUID> findEnabledUserIds(UUID profileId, Role role) {
        return profileId == null ? List.of() : users.findEnabledIds(profileId, AppRole.valueOf(role.name()));
    }
}
