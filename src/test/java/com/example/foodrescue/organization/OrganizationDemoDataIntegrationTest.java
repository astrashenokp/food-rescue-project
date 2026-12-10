package com.example.foodrescue.organization;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestProfiles;
import com.example.foodrescue.common.OrganizationAccess;
import com.example.foodrescue.organization.internal.OrganizationDemoData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class OrganizationDemoDataIntegrationTest {

    @Autowired
    OrganizationAccess access;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    List<ApplicationRunner> runners;

    @Test
    void demoOrganizations_AreVerifiedWithTheAgreedIds() {
        assertThat(access.isVerifiedDonor(TestProfiles.DONOR_A)).isTrue();
        assertThat(access.isVerifiedFund(TestProfiles.FUND_A)).isTrue();
        assertThat(access.isVerifiedFund(TestProfiles.FUND_B)).isTrue();
    }

    @Test
    void access_WrongTypeOrUnknownOrganization_IsDenied() {
        assertThat(access.isVerifiedFund(TestProfiles.DONOR_A)).isFalse();
        assertThat(access.isVerifiedDonor(TestProfiles.FUND_A)).isFalse();
        assertThat(access.isVerifiedDonor(TestProfiles.DONOR_B)).isFalse();
    }

    @Test
    void run_Twice_DoesNotDuplicateDemoOrganizations() throws Exception {
        long before = jdbc.sql("select count(*) from organizations").query(Long.class).single();
        ApplicationArguments arguments = new DefaultApplicationArguments();

        for (ApplicationRunner runner : runners) {
            if (runner instanceof OrganizationDemoData) {
                runner.run(arguments);
            }
        }

        assertThat(jdbc.sql("select count(*) from organizations").query(Long.class).single()).isEqualTo(before);
    }
}
