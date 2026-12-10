package com.example.foodrescue.delivery;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

@TestConfiguration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "foodrescue.delivery.tests.local",
        havingValue = "false",
        matchIfMissing = true)
@Import(com.example.foodrescue.TestcontainersConfiguration.class)
public class DeliveryIntegrationDatabase {
}
