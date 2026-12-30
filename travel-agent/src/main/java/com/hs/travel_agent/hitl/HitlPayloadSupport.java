package com.hs.travel_agent.hitl;

import com.hs.travel_agent.domain.WorkflowStage;

/** Parses compact route/stage strings stored in the HITL index. */
public final class HitlPayloadSupport {

	private HitlPayloadSupport() {
	}

	public record RouteAndStage(String route, WorkflowStage stage) {
	}

	public static RouteAndStage parse(String payloadJson) {
		if (payloadJson == null || !payloadJson.contains("|")) {
			return new RouteAndStage("Trip", WorkflowStage.SEARCHING);
		}
		int sep = payloadJson.indexOf('|');
		String route = payloadJson.substring(0, sep);
		WorkflowStage stage = WorkflowStage.valueOf(payloadJson.substring(sep + 1));
		return new RouteAndStage(route, stage);
	}
}