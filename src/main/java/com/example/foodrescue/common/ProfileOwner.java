package com.example.foodrescue.common;

import java.util.UUID;

public interface ProfileOwner {

    UUID getProfileId();

    default UUID getUserId() {
        return null;
    }
}
