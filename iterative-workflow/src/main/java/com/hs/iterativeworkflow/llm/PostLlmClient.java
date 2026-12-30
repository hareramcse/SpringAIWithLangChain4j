package com.hs.iterativeworkflow.llm;

import com.hs.iterativeworkflow.domain.PostEvaluation;

public interface PostLlmClient {

	String generatePost(String topic);

	PostEvaluation evaluatePost(String post);

	String optimizePost(String topic, String post, String feedback);
}