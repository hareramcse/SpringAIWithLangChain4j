package com.hs.travel_agent.config;

import javax.sql.DataSource;

import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.MemorySaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaverV2;
import org.bsc.langgraph4j.serializer.std.ObjectStreamStateSerializer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.hs.travel_agent.workflow.TravelWorkflowState;

@Configuration
public class LangGraphCheckpointConfig {

	@Bean
	@ConditionalOnProperty(name = "app.langgraph.checkpoint.store", havingValue = "postgres", matchIfMissing = true)
	public BaseCheckpointSaver postgresCheckpointSaver(DataSource dataSource) throws Exception {
		return PostgresSaverV2.builder()
				.datasource(dataSource)
				.stateSerializer(new ObjectStreamStateSerializer<>(TravelWorkflowState::new))
				.createTables(false)
				.build();
	}

	@Bean
	@ConditionalOnProperty(name = "app.langgraph.checkpoint.store", havingValue = "memory")
	public BaseCheckpointSaver memoryCheckpointSaver() {
		return new MemorySaver();
	}
}