package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.delivery.ReportType;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.database.JdbcPagingItemReader;
import org.springframework.batch.infrastructure.item.database.JpaItemWriter;
import org.springframework.batch.infrastructure.item.database.Order;
import org.springframework.batch.infrastructure.item.database.builder.JdbcPagingItemReaderBuilder;
import org.springframework.batch.infrastructure.item.database.builder.JpaItemWriterBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Reader -> Processor -> Writer. The framework owns chunk transactions and reader checkpoints.
 */
@Configuration(proxyBeanMethods = false)
public class MonthlyReportBatchConfiguration {
    public static final int CHUNK_SIZE = 10;

    public record ReportScope(UUID organizationId, ReportType type) {
        public static final UUID GLOBAL = new UUID(0L, 1L);
    }

    @Bean
    public Job monthlyReportJob(JobRepository repository, Step monthlyReportStep) {
        return new JobBuilder("monthlyReportJob", repository).start(monthlyReportStep).build();
    }

    @Bean
    @StepScope
    public JdbcPagingItemReader<ReportScope> monthlyReportReader(DataSource dataSource)
            throws Exception {
        Map<String, Order> sortKeys = new LinkedHashMap<>();
        sortKeys.put("scope_order", Order.ASCENDING);
        sortKeys.put("organization_id", Order.ASCENDING);
        // The pair (scope_order, organization_id) uniquely orders the input. Admin is last.
        return new JdbcPagingItemReaderBuilder<ReportScope>()
                .name("monthlyReportReader")
                .dataSource(dataSource)
                .selectClause("SELECT scope_order, organization_id, report_type")
                .fromClause(
                        """
                                FROM (
                                    SELECT DISTINCT 1 AS scope_order, donor_org_id AS organization_id,
                                        'DONOR' AS report_type FROM food_lots
                                    UNION ALL
                                    SELECT DISTINCT 2 AS scope_order, organization_id,
                                        'FUND' AS report_type FROM destination_points
                                    UNION ALL
                                    SELECT 3 AS scope_order, CAST('00000000-0000-0000-0000-000000000001' AS UUID)
                                        AS organization_id, 'ADMIN' AS report_type
                                ) report_scopes
                                """)
                .sortKeys(sortKeys)
                .pageSize(CHUNK_SIZE)
                .saveState(true)
                .rowMapper(
                        (rs, row) ->
                                new ReportScope(
                                        UUID.fromString(rs.getString("organization_id")),
                                        ReportType.valueOf(rs.getString("report_type"))))
                .build();
    }

    @Bean
    @StepScope
    public ItemProcessor<ReportScope, MonthlyReport> monthlyReportProcessor(
            MonthlyReportAggregator aggregator, @Value("#{jobParameters['period']}") String period) {
        // Returning null filters an already persisted report during a restart.
        return scope -> aggregator.build(period, scope);
    }

    @Bean
    public JpaItemWriter<MonthlyReport> monthlyReportWriter(
            EntityManagerFactory entityManagerFactory) {
        return new JpaItemWriterBuilder<MonthlyReport>()
                .entityManagerFactory(entityManagerFactory)
                .usePersist(true)
                .build();
    }

    @Bean
    public Step monthlyReportStep(
            JobRepository repository,
            PlatformTransactionManager transactionManager,
            JdbcPagingItemReader<ReportScope> monthlyReportReader,
            ItemProcessor<ReportScope, MonthlyReport> monthlyReportProcessor,
            JpaItemWriter<MonthlyReport> monthlyReportWriter) {
        return new StepBuilder("monthlyReportStep", repository)
                .<ReportScope, MonthlyReport>chunk(CHUNK_SIZE)
                .transactionManager(transactionManager)
                .reader(monthlyReportReader)
                .processor(monthlyReportProcessor)
                .writer(monthlyReportWriter)
                .build();
    }
}
