package com.hs.iterativeworkflow;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = { "app.llm.mock=true", "spring.profiles.active=" })
class IterativeWorkflowApplicationTests {

	@Test
	void contextLoads() {
	}
}