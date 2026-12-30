package com.hs.sequentialworkflow.workflow;

import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.sequentialworkflow.api.dto.BlogRunRequest;
import com.hs.sequentialworkflow.api.dto.BlogRunResponse;
import com.hs.sequentialworkflow.api.dto.BlogWorkflowStep;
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
		String title = request.title();
		String outline = state.outline();
		String content = state.content();
		List<BlogWorkflowStep> steps = List.of(
				new BlogWorkflowStep(
						1,
						"sequential",
						BlogGraphFactory.NODE_OUTLINE,
						"Create outline",
						"Input title: \"" + title + "\"\n\nOutline produced:\n" + (outline != null ? outline : "")),
				new BlogWorkflowStep(
						2,
						"sequential",
						BlogGraphFactory.NODE_BLOG,
						"Write blog",
						"Used title + outline from step 1.\n\nDraft produced:\n" + (content != null ? content : "")));
		return new BlogRunResponse(title, outline, content, steps);
	}
}