package com.example.foodrescue.delivery;

import com.example.foodrescue.common.BusinessRuleException;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import com.example.foodrescue.delivery.internal.report.MonthlyReportLauncher;
import com.example.foodrescue.delivery.internal.report.MonthlyReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MonthlyReportLauncherTest {
    @Mock
    JobOperator operator;
    @Mock
    JobRepository jobs;
    @Mock
    Job job;
    @Mock
    MonthlyReportRepository reports;
    MonthlyReportLauncher launcher;

    @BeforeEach
    void setUp() {
        launcher =
                new MonthlyReportLauncher(
                        operator,
                        jobs,
                        job,
                        reports,
                        Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC));
        lenient().when(job.getName()).thenReturn("monthlyReportJob");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12", "2027-01", "2026-13", "2026-00", "26-01", "", "2026-1"})
    void unfinishedAndMalformedMonthsAreRejected(String period) {
        assertThatThrownBy(() -> launcher.generate(period)).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(operator);
    }

    @Test
    void alreadyPersistedPeriodIsIdempotentWithoutLaunchingAgain() {
        when(reports.existsByPeriodAndOrganizationIdAndReportType(
                "2026-11", ReportScope.GLOBAL, ReportType.ADMIN))
                .thenReturn(true);
        assertThat(launcher.generate("2026-11").status()).isEqualTo("COMPLETED");
        verifyNoInteractions(operator, jobs);
    }

    @Test
    void failedExecutionIsRestartedInsteadOfCreatingANewInstance() throws Exception {
        JobExecution failed = mock(JobExecution.class), completed = mock(JobExecution.class);
        when(jobs.getLastJobExecution(eq("monthlyReportJob"), any())).thenReturn(failed);
        when(failed.getStatus()).thenReturn(BatchStatus.FAILED);
        when(operator.restart(failed)).thenReturn(completed);
        when(completed.getStatus()).thenReturn(BatchStatus.COMPLETED);
        when(completed.getId()).thenReturn(42L);
        assertThat(launcher.generate("2026-11").executionId()).isEqualTo(42L);
        verify(operator).restart(failed);
        verify(operator, never()).start(any(Job.class), any());
    }
}
