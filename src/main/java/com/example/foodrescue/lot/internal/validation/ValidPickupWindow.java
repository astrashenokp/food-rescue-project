package com.example.foodrescue.lot.internal.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = PickupWindowValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPickupWindow {

    String message() default "pickupTo має бути пізніше за pickupFrom";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
