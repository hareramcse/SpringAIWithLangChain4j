package com.hs.research.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Runnable entry point (research-app). Component scan covers {@code com.hs.research.*};
 * JPA repositories and entities live in library modules (rag, workflow, safety), so
 * they are registered explicitly (Boot only auto-scans under {@code com.hs.research.app}).
 */
@SpringBootApplication(scanBasePackages = "com.hs.research")
@EnableJpaRepositories(basePackages = "com.hs.research")
@EntityScan(basePackages = "com.hs.research")
public class SpringAiResearchApplication {

	public static void main(String[] args) {
		SpringApplication.run(SpringAiResearchApplication.class, args);
	}

}
