package com.example.foodrescue.security.user;

import com.example.foodrescue.common.ProfileOwner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "app_users")
public class AppUser implements UserDetails, ProfileOwner {

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppRole role;

    @Column(nullable = false)
    private boolean enabled;

    private UUID profileId;

    protected AppUser() {
    }

    public AppUser(UUID id, String username, String password, AppRole role) {
        this(id, username, password, role, null);
    }

    public AppUser(UUID id, String username, String password, AppRole role, UUID profileId) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.role = role;
        this.enabled = true;
        this.profileId = profileId;
    }

    public UUID getId() {
        return id;
    }

    @Override
    public UUID getUserId() {
        return getId();
    }

    @Override
    public UUID getProfileId() {
        return profileId;
    }

    public AppRole getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AppUser other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
