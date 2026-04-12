package com.devmatch.domain.matching.batch;

import com.devmatch.domain.matching.MatchingService;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.database.JdbcCursorItemReader;
import org.springframework.batch.item.database.builder.JdbcCursorItemReaderBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Daily full-recompute job. Reads every RECRUITING project id via a streaming cursor,
 * then fans each one into {@link MatchingService#recomputeForProject(Long)}. Chunk
 * size of 50 amortises the JDBC round-trip without pinning too many project
 * recompute fan-outs inside one transaction.
 *
 * <p>{@code spring.batch.job.enabled=false} keeps this from firing at boot; only
 * {@link MatchingScheduler} triggers it on cron.
 */
@Slf4j
@Configuration
public class MatchingJobConfig {

    public static final String JOB_NAME = "matchingJob";

    @Bean
    public JdbcCursorItemReader<Long> recruitingProjectReader(DataSource dataSource) {
        return new JdbcCursorItemReaderBuilder<Long>()
            .name("recruitingProjectReader")
            .dataSource(dataSource)
            .sql("SELECT id FROM projects WHERE status = 'RECRUITING' ORDER BY id")
            .rowMapper((rs, rowNum) -> rs.getLong("id"))
            .build();
    }

    @Bean
    public ItemProcessor<Long, Long> matchingItemProcessor() {
        return projectId -> projectId; // passthrough; extension point for filters.
    }

    @Bean
    public ItemWriter<Long> matchingItemWriter(MatchingService matchingService) {
        return chunk -> {
            for (Long projectId : chunk.getItems()) {
                try {
                    matchingService.recomputeForProject(projectId);
                } catch (Exception e) {
                    // rethrow so the skip policy on the step can decide.
                    throw new MatchingBatchException("recompute failed projectId=" + projectId, e);
                }
            }
        };
    }

    @Bean
    public Step matchingStep(JobRepository jobRepository,
                             PlatformTransactionManager txManager,
                             JdbcCursorItemReader<Long> recruitingProjectReader,
                             ItemProcessor<Long, Long> matchingItemProcessor,
                             ItemWriter<Long> matchingItemWriter) {
        return new StepBuilder("matchingStep", jobRepository)
            .<Long, Long>chunk(50, txManager)
            .reader(recruitingProjectReader)
            .processor(matchingItemProcessor)
            .writer(matchingItemWriter)
            .faultTolerant()
            .skip(MatchingBatchException.class)
            .skipLimit(3)
            .build();
    }

    @Bean
    public Job matchingJob(JobRepository jobRepository, Step matchingStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
            .start(matchingStep)
            .build();
    }

    /** Dedicated exception so the step's skip policy is precise. */
    public static class MatchingBatchException extends RuntimeException {
        public MatchingBatchException(String msg, Throwable cause) {
            super(msg, cause);
        }
    }
}
