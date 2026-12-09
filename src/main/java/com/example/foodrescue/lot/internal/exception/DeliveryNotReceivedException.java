package com.example.foodrescue.lot.internal.exception;

import com.example.foodrescue.common.BusinessRuleException;

import java.util.UUID;

public class DeliveryNotReceivedException extends BusinessRuleException {

    public DeliveryNotReceivedException(UUID lotId) {
        super("За лотом " + lotId + " немає отриманої доставки");
    }
}
