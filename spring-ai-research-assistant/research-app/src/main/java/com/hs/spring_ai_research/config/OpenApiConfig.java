package com.hs.spring_ai_research.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;

/**
 * OpenAPI metadata for SpringDoc (Swagger UI at {@code /swagger-ui.html}).
 */
@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI researchAssistantOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("AI Research Assistant API")
						.description("""
								Multi-module Spring Boot service: LangGraph4j orchestrates Researcher → Writer → Reviewer;
								LangChain4j + OpenAI for LLM/embeddings; PostgreSQL/pgvector for JPA and vectors.

								Primary flow: POST /api/research — guardrails, semantic cache, LangGraph pipeline, output guardrails.

								Workflow: POST /api/workflow/start uses the same graph with JPA audit; resume re-runs the pipeline (not LangGraph checkpoints).

								Evaluation: POST /api/eval/regression uses RAG + fast model on gold data (not the full multi-agent graph).

								Security: set app.security.api-key (API_KEY env); send X-API-Key on /api/admin, /api/dx, /api/security.

								Full documentation: /docs.html · Operator UI: /index.html
								""")
						.version("0.0.1-SNAPSHOT")
						.license(new License()
								.name("Apache 2.0")
								.url("https://www.apache.org/licenses/LICENSE-2.0")));
	}
}