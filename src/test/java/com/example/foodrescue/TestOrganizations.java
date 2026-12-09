package com.example.foodrescue;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

public final class TestOrganizations {

    private TestOrganizations() {
    }

    public static void put(JdbcClient jdbc, UUID id, String type, boolean verified) {
        int updated = jdbc.sql("update organizations set verified = ? where id = ?")
                .param(verified).param(id).update();
        if (updated > 0) {
            return;
        }
        jdbc.sql("""
                        insert into organizations
                        (id, version, name, type, tax_id, verified, contact_phone, city, street, building)
                        values (?, 0, ?, ?, ?, ?, '+380440000009', 'Київ', 'вул. Тестова', '1')
                        """)
                .param(id)
                .param("Тестова організація " + id.toString().substring(30))
                .param(type)
                .param(id.toString().replace("-", "").substring(16, 24))
                .param(verified)
                .update();
    }
}
