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
class LangfuseOtlpCredentialsCheck {

	private static final Logger log = LoggerFactory.getLogger(LangfuseOtlpCredentialsCheck.class);

	@Value("${langfuse.secret-key:}")
	private String secretKey;

	@Value("${langfuse.project-id:}")
	private String projectId;

	@Value("${langfuse.base-url:}")
	private String baseUrl;

	@EventListener(ApplicationReadyEvent.class)
	void warnIfMisconfigured() {
		if (!StringUtils.hasText(secretKey)) {
			log.warn(
					"Langfuse OTLP: LANGFUSE_SECRET_KEY is empty. Set the secret key (sk-lf-...) from Langfuse project settings.");
		}
		else if (secretKey.startsWith("pk-lf-")) {
			log.warn(
					"Langfuse OTLP: LANGFUSE_SECRET_KEY looks like a public key (pk-lf-). Use the secret key (sk-lf-...) for Bearer auth.");
		}
		else if (!secretKey.startsWith("sk-lf-")) {
			log.warn("Langfuse OTLP: LANGFUSE_SECRET_KEY should start with sk-lf-; check the value from Langfuse.");
		}
		if (!StringUtils.hasText(projectId)) {
			log.warn(
					"Langfuse OTLP: LANGFUSE_PROJECT_ID is empty. Langfuse requires the langfuse-project-id header — without it exports return HTTP 401.");
		}
		if (StringUtils.hasText(baseUrl)) {
			log.info("Langfuse OTLP: exporting traces to {} (region must match your project; US projects use https://us.cloud.langfuse.com)",
					baseUrl);
		}
	}

}