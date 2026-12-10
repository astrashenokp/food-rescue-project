package com.example.foodrescue.delivery;

import com.example.foodrescue.common.SchedulingTestSupport;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DeliveryIntegrationTest
class FailStaleDeliveriesJobIntegrationTest extends SchedulingTestSupport {

    private static final String LOCK_NAME = "failStaleDeliveries";

    @Autowired
    FailStaleDeliveriesJob job;
    @Autowired
    LockProvider lockProvider;
    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    UserDetailsService users;

    @Test
    void run_ShouldFailOnlyStalePickedUpDeliveries() throws Exception {
        UUID stale = pickedUpLot(Duration.ofHours(7));
        UUID secondStale = pickedUpLot(Duration.ofHours(8));
        UUID recent = pickedUpLot(Duration.ofHours(5));
        UUID delivered = fixtures().createDeliveredLot();
        setPickupAge(delivered, Duration.ofHours(9));
        UUID reserved = fixtures().reserveLot();
        Map<String, Object> recentBefore = lotRow(recent);
        Map<String, Object> deliveredBefore = lotRow(delivered);
        Map<String, Object> reservedBefore = lotRow(reserved);

        job.run();

        assertFailed(stale);
        assertFailed(secondStale);
        assertThat(lotRow(recent)).isEqualTo(recentBefore);
        assertThat(lotRow(delivered)).isEqualTo(deliveredBefore);
        assertThat(lotRow(reserved)).isEqualTo(reservedBefore);
        assertThat(failedHistoryCount(recent)).isZero();
        assertThat(failedHistoryCount(delivered)).isZero();
        assertThat(failedHistoryCount(reserved)).isZero();
    }

    @Test
    void run_CalledTwice_ShouldChangeNothingTheSecondTime() throws Exception {
        UUID stale = pickedUpLot(Duration.ofHours(7));

        job.run();
        assertFailed(stale);
        Map<String, Object> afterFirstRun = lotRow(stale);
        resetLocks();
        job.run();

        assertThat(lotRow(stale)).isEqualTo(afterFirstRun);
        assertThat(failedHistoryCount(stale)).isEqualTo(1);
    }

    @Test
    void run_WhenAnotherNodeHoldsTheLock_ShouldSkipUntilItIsReleased() throws Exception {
        UUID stale = pickedUpLot(Duration.ofHours(7));
        Map<String, Object> before = lotRow(stale);
        Optional<SimpleLock> lock =
                lockProvider.lock(
                        new LockConfiguration(Instant.now(), LOCK_NAME, Duration.ofMinutes(1), Duration.ZERO));
        assertThat(lock).isPresent();

        try {
            job.run();
            assertThat(lotRow(stale)).isEqualTo(before);
            assertThat(failedHistoryCount(stale)).isZero();
        } finally {
            lock.orElseThrow().unlock();
        }
        job.run();

        assertFailed(stale);
    }

    private DeliveryTestFixtures fixtures() {
        return new DeliveryTestFixtures(mvc, jdbc, users);
    }

    private UUID pickedUpLot(Duration age) throws Exception {
        UUID id = fixtures().reserveLot();
        fixtures().pickup(id);
        setPickupAge(id, age);
        return id;
    }

    private void setPickupAge(UUID id, Duration age) {
        jdbc.sql("update deliveries set picked_up_at = ? where lot_id = ?")
                .params(Timestamp.from(Instant.now().minus(age)), id)
                .update();
    }

    private Map<String, Object> lotRow(UUID id) {
        return jdbc.sql("select status, version from food_lots where id = ?")
                .param(id)
                .query()
                .singleRow();
    }

    private long failedHistoryCount(UUID id) {
        return jdbc.sql(
                        "select count(*) from lot_status_history where lot_id = ? and from_status = 'PICKED_UP'"
                                + " and to_status = 'FAILED'")
                .param(id)
                .query(Long.class)
                .single();
    }

    private void assertFailed(UUID id) {
        assertThat(lotRow(id)).containsEntry("status", "FAILED");
        assertThat(failedHistoryCount(id)).isEqualTo(1);
    }
}
