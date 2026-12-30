package com.hs.sequentialworkflow.llm;

public interface SequentialLlmClient {

	String answerQuestion(String question);

	String createOutline(String title);

	String createBlog(String title, String outline);
}