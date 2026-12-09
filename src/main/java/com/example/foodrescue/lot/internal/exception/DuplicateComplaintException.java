package com.example.foodrescue.lot.internal.exception;

import com.example.foodrescue.common.ConflictException;

import java.util.UUID;

public class DuplicateComplaintException extends ConflictException {

    public DuplicateComplaintException(UUID lotId) {
        super("Скаргу на лот " + lotId + " від цього фонду вже подано");
    }
}
