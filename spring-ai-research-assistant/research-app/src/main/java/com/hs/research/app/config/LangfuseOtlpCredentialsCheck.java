package com.hs.research.app.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Warns when OTLP export is enabled but Langfuse credentials are incomplete (common cause of HTTP 401).
 */
@Component
@ConditionalOnProperty(name = "management.tracing.export.otlp.enabled", havingValue = "true")
public class LangfuseOtlpCredentialsCheck {

	private static final Logger log = LoggerFactory.getLogger(LangfuseOtlpCredentialsCheck.class);

	private static final String PLACEHOLDER = "REPLACE_ME";

	@Value("${langfuse.secret-key:}")
	private String secretKey;

	@Value("${langfuse.project-id:}")
	private String projectId;

	@Value("${langfuse.base-url:}")
	private String baseUrl;

	@EventListener(ApplicationReadyEvent.class)
	void warnIfMisconfigured() {
		validateSecretKey();
		validateProjectId();
		if (StringUtils.hasText(baseUrl)) {
			log.info("Langfuse OTLP: traces → {} (host must match your Langfuse region)", baseUrl);
		}
	}

	private void validateSecretKey() {
		if (!StringUtils.hasText(secretKey) || secretKey.contains(PLACEHOLDER)) {
			log.warn("Langfuse OTLP: set langfuse.secret-key / LANGFUSE_SECRET_KEY (sk-lf-... from project settings).");
			return;
		}
		if (secretKey.startsWith("pk-lf-")) {
			log.warn("Langfuse OTLP: use the secret key (sk-lf-...), not the public key (pk-lf-...), for Bearer auth.");
		}
		else if (!secretKey.startsWith("sk-lf-")) {
			log.warn("Langfuse OTLP: secret key should start with sk-lf-.");
		}
	}

	private void validateProjectId() {
		if (!StringUtils.hasText(projectId) || projectId.contains(PLACEHOLDER)) {
			log.warn("Langfuse OTLP: set langfuse.project-id / LANGFUSE_PROJECT_ID (OTLP header; missing → HTTP 401).");
		}
	}

}