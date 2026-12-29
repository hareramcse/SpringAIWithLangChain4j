package com.hs.research.app.config;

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

								Primary flow: POST /api/research/runs (async + SSE) or POST /api/research/with-document (multipart ingest + run).

								Workflow: checkpoints in PostgreSQL (langgraph4j); resume-run continues from the last graph node when a pending checkpoint exists.

								Evaluation: GET /api/eval/golden-questions, POST /api/eval/run (Dokimos RAG quality).

								Security: when API_KEY is set, send X-API-Key on all /api/* requests (including research, upload, workflow).

								Full documentation: /docs.html · Operator UI: /index.html
								""")
						.version("0.0.1-SNAPSHOT")
						.license(new License()
								.name("Apache 2.0")
								.url("https://www.apache.org/licenses/LICENSE-2.0")));
	}
}