package com.hs.sequentialworkflow.llm;

public interface SequentialLlmClient {

	String createOutline(String title);

	String createBlog(String title, String outline);
}