package com.example.foodrescue.delivery;

import java.lang.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
    properties = {"foodrescue.alerts.timeout=500ms", "foodrescue.scheduling.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({
  DeliveryIntegrationDatabase.class,
  DeliveryOrganizationTestConfiguration.class,
  com.example.foodrescue.AlertsStubConfiguration.class,
  com.example.foodrescue.StubChatModelConfiguration.class
})
@Sql(
    scripts = {
      "/sql/reset-delivery.sql",
      "/sql/reset-volunteer.sql",
      "/sql/reset-lot.sql",
      "/sql/reset-audit.sql"
    },
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
public @interface DeliveryIntegrationTest {}
