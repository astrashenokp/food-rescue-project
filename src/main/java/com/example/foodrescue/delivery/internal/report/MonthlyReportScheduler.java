package com.example.foodrescue.delivery.internal.report;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "foodrescue.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class MonthlyReportScheduler {
    private final MonthlyReportLauncher launcher;
    private final Clock clock;

    public MonthlyReportScheduler(MonthlyReportLauncher launcher, Clock clock) {
        this.launcher = launcher;
        this.clock = clock;
    }

    @Scheduled(cron = "${foodrescue.reports.cron}", zone = "UTC")
    @SchedulerLock(name = "monthlyReports", lockAtMostFor = "2h", lockAtLeastFor = "1m")
    public void generatePreviousMonth() {
        launcher.generate(YearMonth.now(clock.withZone(ZoneOffset.UTC)).minusMonths(1).toString());
    }
}
