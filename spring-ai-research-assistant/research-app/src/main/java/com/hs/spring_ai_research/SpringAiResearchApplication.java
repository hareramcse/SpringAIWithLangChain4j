package com.hs.spring_ai_research;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Runnable entry point (research-app). Component scan and JPA metadata cover
 * {@code com.hs.spring_ai_research.*} types shipped from all library modules.
 */
@SpringBootApplication(scanBasePackages = "com.hs.spring_ai_research")
public class SpringAiResearchApplication {

	public static void main(String[] args) {
		SpringApplication.run(SpringAiResearchApplication.class, args);
	}

}
