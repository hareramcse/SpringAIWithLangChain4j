package com.hs.spring_ai_rag;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = { SpringAiRagApplication.class, InMemoryRagTestConfig.class })
@ActiveProfiles("test")
class SpringAiRagApplicationTests {

	@Test
	void contextLoads() {
	}

}