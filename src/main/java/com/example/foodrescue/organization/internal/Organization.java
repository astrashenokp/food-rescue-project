package com.example.foodrescue.organization.internal;

import com.example.foodrescue.organization.OrganizationType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "organizations")
public class Organization {

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrganizationType type;

    @Column(nullable = false, unique = true, length = 10)
    private String taxId;

    private boolean verified;

    @Column(nullable = false, length = 13)
    private String contactPhone;

    @Embedded
    private Address address;

    protected Organization() {
    }

    public Organization(UUID id, String name, OrganizationType type, String taxId, String contactPhone, Address address) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.taxId = taxId;
        this.contactPhone = contactPhone;
        this.address = address;
    }

    public void update(String name, OrganizationType type, String taxId, String contactPhone, Address address) {
        this.name = name;
        this.type = type;
        this.taxId = taxId;
        this.contactPhone = contactPhone;
        this.address = address;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public OrganizationType getType() {
        return type;
    }

    public String getTaxId() {
        return taxId;
    }

    public boolean isVerified() {
        return verified;
    }

    public void setVerified(boolean verified) {
        this.verified = verified;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public Address getAddress() {
        return address;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Organization other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
