package com.example.foodrescue.lot.internal.exception;

import com.example.foodrescue.common.NotFoundException;

import java.util.UUID;

public class ComplaintNotFoundException extends NotFoundException {

    public ComplaintNotFoundException(UUID id) {
        super("Скаргу " + id + " не знайдено");
    }
}
