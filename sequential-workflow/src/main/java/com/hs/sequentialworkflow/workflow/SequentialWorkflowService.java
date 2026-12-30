package com.hs.sequentialworkflow.workflow;

import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.sequentialworkflow.api.dto.BlogRunRequest;
import com.hs.sequentialworkflow.api.dto.BlogRunResponse;
import com.hs.sequentialworkflow.workflow.blog.BlogGraphFactory;
import com.hs.sequentialworkflow.workflow.blog.BlogState;

@Service
public class SequentialWorkflowService {

	private final GraphInvoker invoker;
	private final BlogGraphFactory blogGraphFactory;

	public SequentialWorkflowService(GraphInvoker invoker, BlogGraphFactory blogGraphFactory) {
		this.invoker = invoker;
		this.blogGraphFactory = blogGraphFactory;
	}

	public BlogRunResponse runBlog(BlogRunRequest request) throws GraphStateException {
		BlogState state = invoker.invoke(
				blogGraphFactory.graph(),
				Map.of(BlogState.TITLE, request.title()));
		return new BlogRunResponse(request.title(), state.outline(), state.content());
	}
}