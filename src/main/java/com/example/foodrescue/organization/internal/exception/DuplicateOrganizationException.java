package com.example.foodrescue.organization.internal.exception;

import com.example.foodrescue.common.ConflictException;

public class DuplicateOrganizationException extends ConflictException {

    public DuplicateOrganizationException(String taxId) {
        super("Організація з податковим кодом " + taxId + " уже існує");
    }
}
