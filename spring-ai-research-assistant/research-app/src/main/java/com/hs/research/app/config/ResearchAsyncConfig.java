package com.hs.research.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class ResearchAsyncConfig {

	@Bean(name = "researchRunExecutor", destroyMethod = "shutdown")
	public ThreadPoolTaskExecutor researchRunExecutor() {
		ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
		ex.setCorePoolSize(2);
		ex.setMaxPoolSize(8);
		ex.setQueueCapacity(32);
		ex.setThreadNamePrefix("research-run-");
		ex.setWaitForTasksToCompleteOnShutdown(false);
		ex.setAwaitTerminationSeconds(3);
		ex.initialize();
		return ex;
	}
}