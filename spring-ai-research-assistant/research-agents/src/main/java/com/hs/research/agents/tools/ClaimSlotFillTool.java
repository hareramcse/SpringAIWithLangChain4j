package com.hs.research.agents.tools;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Tool: {@code claim_slot_fill} — report sections may only use validated chunk evidence.
 */
@Component
public class ClaimSlotFillTool {

	public record FilledSlots(String executiveSummarySlot, String keyFindingsSlot, String limitationsSlot) {}

	public FilledSlots fillSlots(List<String> allowedChunkIds, String markedKbContext, List<String> abstainedSubQuestions) {
		Map<String, String> byId = ChunkEvidenceUtil.parseMarkedContext(markedKbContext);
		List<String> allowed = allowedChunkIds == null ? List.of() : allowedChunkIds;
		String findings = allowed.stream()
				.filter(byId::containsKey)
				.map(id -> "- " + byId.get(id).replace("\n", " "))
				.collect(Collectors.joining("\n"));
		if (findings.isBlank()) {
			findings = "(no chunk-bound bullets — use brief only if present)";
		}
		String summary = allowed.stream()
				.limit(2)
				.filter(byId::containsKey)
				.map(byId::get)
				.map(t -> t.length() > 400 ? t.substring(0, 400) + "…" : t)
				.collect(Collectors.joining("\n\n"));
		String limitations = abstainedSubQuestions == null || abstainedSubQuestions.isEmpty()
				? "- All planned sub-questions had some KB evidence."
				: abstainedSubQuestions.stream()
						.map(q -> "- No KB evidence for: " + q)
						.collect(Collectors.joining("\n"));
		return new FilledSlots(
				summary.isBlank() ? "(derive only from key findings slot)" : summary,
				findings,
				limitations);
	}

	public String formatForWriter(FilledSlots slots) {
		return """
				## Evidence slots (tool: claim_slot_fill — do NOT add facts outside these slots)

				### Executive summary slot
				%s

				### Key findings slot
				%s

				### Limitations slot
				%s""".formatted(slots.executiveSummarySlot(), slots.keyFindingsSlot(), slots.limitationsSlot());
	}
}