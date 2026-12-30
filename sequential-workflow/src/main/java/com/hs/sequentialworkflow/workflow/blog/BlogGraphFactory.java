package com.hs.sequentialworkflow.workflow.blog;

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
public class BlogGraphFactory {

	private static final String NODE_OUTLINE = "create_outline";
	private static final String NODE_BLOG = "create_blog";

	private final SequentialLlmClient llm;
	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<BlogState>> graph = new AtomicReference<>();

	public BlogGraphFactory(SequentialLlmClient llm, BaseCheckpointSaver checkpointSaver) {
		this.llm = llm;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<BlogState> graph() throws GraphStateException {
		CompiledGraph<BlogState> cached = graph.get();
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

	private StateGraph<BlogState> build() throws GraphStateException {
		return new StateGraph<>(BlogState.SCHEMA, BlogState::new)
				.addNode(NODE_OUTLINE, node_async(this::createOutline))
				.addNode(NODE_BLOG, node_async(this::createBlog))
				.addEdge(START, NODE_OUTLINE)
				.addEdge(NODE_OUTLINE, NODE_BLOG)
				.addEdge(NODE_BLOG, END);
	}

	private Map<String, Object> createOutline(BlogState state) {
		String outline = llm.createOutline(state.title());
		return Map.of(BlogState.OUTLINE, outline);
	}

	private Map<String, Object> createBlog(BlogState state) {
		String outline = state.outline() != null ? state.outline() : "";
		String content = llm.createBlog(state.title(), outline);
		return Map.of(BlogState.CONTENT, content);
	}
}