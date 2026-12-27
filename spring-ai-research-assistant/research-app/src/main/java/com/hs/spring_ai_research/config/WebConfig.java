package com.hs.spring_ai_research.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** MVC aliases for the operator console. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		registry.addRedirectViewController("/app", "/index.html");
		registry.addRedirectViewController("/console", "/index.html");
		registry.addRedirectViewController("/docs", "/docs.html");
	}
}