package com.hs.research.app.config;

import javax.sql.DataSource;

import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaverV2;
import org.bsc.langgraph4j.serializer.std.ObjectStreamStateSerializer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.hs.research.agents.graph.ResearchPipelineState;

@Configuration
@ConditionalOnProperty(name = "app.langgraph.checkpoint.enabled", havingValue = "true", matchIfMissing = true)
public class LangGraphCheckpointConfig {

	@Bean
	public BaseCheckpointSaver langGraphCheckpointSaver(DataSource dataSource) throws Exception {
		return PostgresSaverV2.builder()
				.datasource(dataSource)
				.stateSerializer(new ObjectStreamStateSerializer<>(ResearchPipelineState::new))
				.createTables(false)
				.build();
	}
}