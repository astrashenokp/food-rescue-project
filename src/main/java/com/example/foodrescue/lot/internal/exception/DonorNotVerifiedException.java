package com.example.foodrescue.lot.internal.exception;

import com.example.foodrescue.common.BusinessRuleException;

public class DonorNotVerifiedException extends BusinessRuleException {

    public DonorNotVerifiedException() {
        super("Організацію донора не верифіковано: публікація лота неможлива");
    }
}
