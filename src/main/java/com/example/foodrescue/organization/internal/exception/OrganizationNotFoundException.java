package com.example.foodrescue.organization.internal.exception;

import com.example.foodrescue.common.NotFoundException;

import java.util.UUID;

public class OrganizationNotFoundException extends NotFoundException {

    public OrganizationNotFoundException(UUID id) {
        super("Організацію " + id + " не знайдено");
    }
}
