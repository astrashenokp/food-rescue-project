package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.BusinessRuleException;
import com.example.foodrescue.common.ConflictException;
import com.example.foodrescue.delivery.GenerateReportRequest;
import com.example.foodrescue.delivery.ReportGenerationResponse;
import com.example.foodrescue.delivery.ReportType;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;

@Service
public class MonthlyReportLauncher {
    private final JobOperator operator;
    private final JobRepository jobRepository;
    private final Job job;
    private final MonthlyReportRepository reports;
    private final Clock clock;

    public MonthlyReportLauncher(
            JobOperator operator,
            JobRepository jobRepository,
            @Qualifier("monthlyReportJob") Job job,
            MonthlyReportRepository reports,
            Clock clock) {
        this.operator = operator;
        this.jobRepository = jobRepository;
        this.job = job;
        this.reports = reports;
        this.clock = clock;
    }

    public ReportGenerationResponse generate(String period) {
        YearMonth month = validate(period);
        if (reports.existsByPeriodAndOrganizationIdAndReportType(
                period, ReportScope.GLOBAL, ReportType.ADMIN))
            return new ReportGenerationResponse(period, null, "COMPLETED");
        var parameters =
                new JobParametersBuilder().addString("period", month.toString()).toJobParameters();
        try {
            var previous = jobRepository.getLastJobExecution(job.getName(), parameters);
            JobExecution execution =
                    previous != null
                            && (previous.getStatus() == BatchStatus.FAILED
                            || previous.getStatus() == BatchStatus.STOPPED)
                            ? operator.restart(previous)
                            : operator.start(job, parameters);
            return new ReportGenerationResponse(period, execution.getId(), execution.getStatus().name());
        } catch (JobExecutionException _) {
            throw new ConflictException("Звіт уже виконується або не може бути запущений повторно");
        }
    }

    public YearMonth validate(String period) {
        try {
            if (period == null || !period.matches(GenerateReportRequest.PERIOD_PATTERN))
                throw new IllegalArgumentException();
            YearMonth month = YearMonth.parse(period);
            if (!month.isBefore(YearMonth.now(clock.withZone(ZoneOffset.UTC))))
                throw new IllegalArgumentException();
            return month;
        } catch (RuntimeException _) {
            throw new BusinessRuleException("Період має бути завершеним місяцем у форматі YYYY-MM");
        }
    }
}
