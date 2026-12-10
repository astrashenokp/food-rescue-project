package com.example.foodrescue.delivery;

import com.example.foodrescue.common.OrganizationAccess;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.UUID;

@TestConfiguration(proxyBeanMethods = false)
public class DeliveryOrganizationTestConfiguration {
    public static final UUID FUND = UUID.fromString("00000000-0000-0000-0000-00000000f001");

    @Bean
    @ConditionalOnMissingBean(OrganizationAccess.class)
    OrganizationAccess deliveryFixtureOrganizations() {
        return new OrganizationAccess() {
            public boolean isVerifiedDonor(UUID id) {
                return com.example.foodrescue.common.DemoData.DONOR.equals(id);
            }

            public boolean isVerifiedFund(UUID id) {
                return FUND.equals(id);
            }
        };
    }
}
