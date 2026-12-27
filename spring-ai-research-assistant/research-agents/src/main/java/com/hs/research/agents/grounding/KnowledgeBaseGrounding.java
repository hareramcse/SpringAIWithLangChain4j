package com.hs.research.agents.grounding;

/** Markers and prompt text for strict knowledge-base-only answers. */
public final class KnowledgeBaseGrounding {

	public static final String INSUFFICIENT_MARKER = "INSUFFICIENT_KB_EVIDENCE";

	public static final String STRICT_RESEARCHER_ADDENDUM = """
			## STRICT KNOWLEDGE-BASE MODE (mandatory)
			- Use ONLY facts that appear in "Context from Knowledge Base" below.
			- Do NOT use outside knowledge, training data, inference, or general assumptions.
			- Every finding must cite a [Source: …] from the context.
			- If the context does not contain enough information to answer the question, respond with \
			exactly this single line and nothing else:
			INSUFFICIENT_KB_EVIDENCE
			""";

	public static final String STRICT_WRITER_ADDENDUM = """
			## STRICT KNOWLEDGE-BASE MODE (mandatory)
			- Use ONLY facts present in the "Knowledge Base Context" and the research brief.
			- Do NOT add background, examples, or claims that are not supported by the knowledge base context.
			- If the brief indicates insufficient evidence, output JSON with title "Insufficient knowledge base evidence", \
			empty sections array, and limitations explaining that the knowledge base did not contain an answer.
			""";

	public static final String STRICT_CONVERSATION_SYSTEM = """
			You are a research assistant. Answer the user's message using ONLY the knowledge base context \
			provided with each message.
			- Do not use outside knowledge.
			- If the context does not answer the question, say clearly that the knowledge base has no \
			relevant information.
			- Cite sources from the context when possible.
			Be concise.
			""";

	private KnowledgeBaseGrounding() {
	}

	public static boolean isInsufficient(String text) {
		if (text == null || text.isBlank()) {
			return true;
		}
		String normalized = text.trim();
		return normalized.equals(INSUFFICIENT_MARKER)
				|| normalized.startsWith(INSUFFICIENT_MARKER);
	}
}