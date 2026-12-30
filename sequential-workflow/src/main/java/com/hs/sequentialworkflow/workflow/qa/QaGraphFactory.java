package com.hs.sequentialworkflow.workflow.qa;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

import com.hs.sequentialworkflow.llm.SequentialLlmClient;

@Component
public class QaGraphFactory {

	private static final String NODE_LLM_QA = "llm_qa";

	private final SequentialLlmClient llm;
	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<QaState>> graph = new AtomicReference<>();

	public QaGraphFactory(SequentialLlmClient llm, BaseCheckpointSaver checkpointSaver) {
		this.llm = llm;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<QaState> graph() throws GraphStateException {
		CompiledGraph<QaState> cached = graph.get();
		if (cached != null) {
			return cached;
		}
		synchronized (this) {
			cached = graph.get();
			if (cached == null) {
				graph.set(cached = build().compile(CompileConfig.builder().checkpointSaver(checkpointSaver).build()));
			}
			return cached;
		}
	}

	private StateGraph<QaState> build() throws GraphStateException {
		return new StateGraph<>(QaState.SCHEMA, QaState::new)
				.addNode(NODE_LLM_QA, node_async(this::llmQa))
				.addEdge(START, NODE_LLM_QA)
				.addEdge(NODE_LLM_QA, END);
	}

	private Map<String, Object> llmQa(QaState state) {
		String answer = llm.answerQuestion(state.question());
		return Map.of(QaState.ANSWER, answer);
	}
}