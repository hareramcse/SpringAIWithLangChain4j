package com.hs.travel_agent.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Boots the full app against in-memory H2. Wins over {@code development} profile / {@code .env} Postgres settings.
 */
@SpringBootTest
public abstract class TravelSpringBootTestBase {

	@DynamicPropertySource
	static void inMemoryDataSource(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url",
				() -> "jdbc:h2:mem:travel;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		registry.add("spring.datasource.username", () -> "sa");
		registry.add("spring.datasource.password", () -> "");
		registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
		registry.add("spring.docker.compose.enabled", () -> "false");
	}
}