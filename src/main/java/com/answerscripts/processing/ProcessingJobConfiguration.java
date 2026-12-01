package com.answerscripts.processing;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableConfigurationProperties(ProcessingSettings.class)
public class ProcessingJobConfiguration {

    @Bean("processingJobExecutor")
    ThreadPoolTaskExecutor processingJobExecutor(ProcessingSettings settings) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(settings.concurrency());
        executor.setMaxPoolSize(settings.concurrency());
        executor.setQueueCapacity(settings.concurrency());
        executor.setThreadNamePrefix("processing-job-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        return executor;
    }
}
