package com.hs.spring_ai_help_desk;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = { SpringAiHelpDeskApplication.class, HelpDeskTestConfig.class })
@ActiveProfiles("test")
class SpringAiHelpDeskApplicationTests {

	@Test
	void contextLoads() {
	}

}