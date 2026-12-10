package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.ReservationExpiredEvent;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.Clock;

@Component
public class ReservationIncidentListener implements CommandLineRunner {
    private final ReservationIncidentRecorder recorder;
    private final JdbcClient jdbc;
    private final Clock clock;

    public ReservationIncidentListener(
            ReservationIncidentRecorder recorder, JdbcClient jdbc, Clock clock) {
        this.recorder = recorder;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void run(String... args) {
        // A persisted collection start lets reports honestly flag months with incomplete history.
        try {
            jdbc.sql(
                            """
                                    INSERT INTO delivery_incident_coverage (id, starts_at)
                                    SELECT 1, :startedAt WHERE NOT EXISTS
                                        (SELECT 1 FROM delivery_incident_coverage WHERE id = 1)
                                    """)
                    .param(
                            "startedAt",
                            clock.instant().atOffset(java.time.ZoneOffset.UTC),
                            java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        } catch (DataIntegrityViolationException ex) {
            if (jdbc.sql("SELECT COUNT(*) FROM delivery_incident_coverage WHERE id = 1")
                    .query(Long.class)
                    .single()
                    == 0L) throw ex;
        }
    }

    @ApplicationModuleListener
    public void on(ReservationExpiredEvent event) {
        // The recorder is a separate bean: its failed transaction rolls back before this check.
        try {
            recorder.recordIncident(event);
        } catch (DataIntegrityViolationException ex) {
            if (!recorder.exists(event)) throw ex;
        }
    }
}
