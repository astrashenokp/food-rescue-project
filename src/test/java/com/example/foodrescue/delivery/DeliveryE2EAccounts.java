package com.example.foodrescue.delivery;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

final class DeliveryE2EAccounts {
    private DeliveryE2EAccounts() {
    }

    static String create(
            JdbcClient jdbc, PasswordEncoder encoder, String role, UUID profile, String password) {
        String username =
                "e2e-" + role.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.sql(
                        "insert into app_users (id,version,username,password,role,enabled,profile_id) values"
                                + " (:id,0,:username,:password,:role,true,:profile)")
                .param("id", UUID.randomUUID())
                .param("username", username)
                .param("password", encoder.encode(password))
                .param("role", role)
                .param("profile", profile)
                .update();
        return username;
    }
}
