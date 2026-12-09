package com.example.foodrescue;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@WithProfile(username = "donorB", role = "DONOR",
        profileId = TestProfiles.DONOR_B_ID,
        userId = "00000000-0000-0000-0000-0000000000e5")
public @interface AsDonorB {
}
