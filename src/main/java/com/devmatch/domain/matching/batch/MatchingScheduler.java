package com.devmatch.domain.matching.batch;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Triggers the daily matching recompute at 03:00 KST. The job itself is defined in
 * {@link MatchingJobConfig}; we simply hand it a fresh {@link JobParameters} each
 * day so Spring Batch treats it as a new execution.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MatchingScheduler {

    private final JobLauncher jobLauncher;
    private final Job matchingJob;

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void runDaily() {
        JobParameters params = new JobParametersBuilder()
            .addString("runId", UUID.randomUUID().toString())
            .addLong("timestamp", System.currentTimeMillis())
            .toJobParameters();
        try {
            log.info("MatchingScheduler: launching matchingJob runId={}", params.getString("runId"));
            jobLauncher.run(matchingJob, params);
        } catch (Exception e) {
            log.error("MatchingScheduler: matchingJob launch failed: {}", e.getMessage(), e);
        }
    }
}
