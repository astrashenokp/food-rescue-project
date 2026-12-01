package com.example.foodrescue.analysis;

import com.example.foodrescue.common.BusinessRuleException;

public class InvalidImageException extends BusinessRuleException {

    public InvalidImageException(String message) {
        super(message);
    }
}
