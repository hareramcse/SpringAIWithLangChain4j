package com.hs.spring_ai_help_desk.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;

@Configuration
public class LangChain4jToolConfig {

	@Bean
	ToolExecutionErrorHandler toolExecutionErrorHandler() {
		return ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm();
	}

	@Bean
	ToolArgumentsErrorHandler toolArgumentsErrorHandler() {
		return ToolArgumentsErrorHandler.sendExceptionMessageToLlm();
	}

}