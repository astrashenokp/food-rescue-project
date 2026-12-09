package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.NotFoundException;

final class WebErrors {

    private WebErrors() {
    }

    static void rethrowAccessProblem(BusinessException ex) {
        if (ex instanceof ForbiddenActionException forbidden) {
            throw forbidden;
        }
        if (ex instanceof NotFoundException notFound) {
            throw notFound;
        }
    }
}
