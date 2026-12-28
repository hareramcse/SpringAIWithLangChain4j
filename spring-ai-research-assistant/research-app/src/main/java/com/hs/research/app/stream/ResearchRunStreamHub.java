package com.hs.research.app.stream;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.common.dto.RunStreamEvent;
import com.hs.research.common.progress.RunEventPublisher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResearchRunStreamHub implements RunEventPublisher {

	private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;
	private static final int MAX_BUFFERED_EVENTS = 64;

	private final ObjectMapper objectMapper;

	private final Map<String, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();
	private final Map<String, Deque<RunStreamEvent>> eventBuffer = new ConcurrentHashMap<>();

	/** Unknown or expired run id — SSE error event instead of HTTP 404 + JSON (breaks {@code text/event-stream}). */
	public SseEmitter rejectUnknownRun(String runId) {
		SseEmitter emitter = new SseEmitter(15_000L);
		try {
			RunStreamEvent event = RunStreamEvent.terminal(
					runId, "failed", null, "Unknown or expired run: " + runId);
			String json = objectMapper.writeValueAsString(event);
			emitter.send(SseEmitter.event().name("terminal").data(json));
			emitter.complete();
		} catch (Exception e) {
			log.debug("SSE reject for run {}: {}", runId, e.getMessage());
			try {
				emitter.complete();
			} catch (Exception ignored) {
				// client may already be gone
			}
		}
		return emitter;
	}

	public SseEmitter subscribe(String runId) {
		SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
		subscribers.computeIfAbsent(runId, id -> new CopyOnWriteArrayList<>()).add(emitter);
		emitter.onCompletion(() -> detach(runId, emitter));
		emitter.onTimeout(() -> detach(runId, emitter));
		emitter.onError(e -> detach(runId, emitter));
		try {
			emitter.send(SseEmitter.event().name("connected").data("{\"runId\":\"" + runId + "\"}"));
			replayBuffered(runId, emitter);
		} catch (IOException e) {
			detach(runId, emitter);
		}
		return emitter;
	}

	@Override
	public void publishPhase(String runId, String phase, String phaseLabel) {
		broadcast(runId, RunStreamEvent.phase(runId, phase, phaseLabel));
	}

	@Override
	public void publishGraphNode(String runId, String graphNode) {
		broadcast(runId, RunStreamEvent.graphNode(runId, graphNode));
	}

	@Override
	public void publishTerminal(String runId, String kind, String message) {
		broadcast(runId, RunStreamEvent.terminal(runId, kind, null, message));
	}

	private void broadcast(String runId, RunStreamEvent event) {
		if (runId == null || runId.isBlank()) {
			return;
		}
		bufferEvent(runId, event);
		String json;
		try {
			json = objectMapper.writeValueAsString(event);
		} catch (JsonProcessingException e) {
			log.debug("SSE serialize skip: {}", e.getMessage());
			return;
		}
		List<SseEmitter> list = subscribers.get(runId);
		if (list == null || list.isEmpty()) {
			return;
		}
		for (SseEmitter emitter : list) {
			sendJson(emitter, runId, event.type(), json);
		}
	}

	private void bufferEvent(String runId, RunStreamEvent event) {
		Deque<RunStreamEvent> deque = eventBuffer.computeIfAbsent(runId, id -> new ArrayDeque<>());
		synchronized (deque) {
			deque.addLast(event);
			while (deque.size() > MAX_BUFFERED_EVENTS) {
				deque.removeFirst();
			}
		}
	}

	private void replayBuffered(String runId, SseEmitter emitter) throws IOException {
		Deque<RunStreamEvent> deque = eventBuffer.get(runId);
		if (deque == null || deque.isEmpty()) {
			return;
		}
		List<RunStreamEvent> snapshot;
		synchronized (deque) {
			snapshot = List.copyOf(deque);
		}
		for (RunStreamEvent event : snapshot) {
			String json = objectMapper.writeValueAsString(event);
			sendJson(emitter, runId, event.type(), json);
		}
	}

	private void sendJson(SseEmitter emitter, String runId, String eventName, String json) {
		try {
			emitter.send(SseEmitter.event().name(eventName).data(json));
		} catch (IOException | IllegalStateException ex) {
			detach(runId, emitter);
		}
	}

	private void detach(String runId, SseEmitter emitter) {
		CopyOnWriteArrayList<SseEmitter> list = subscribers.get(runId);
		if (list != null) {
			list.remove(emitter);
			if (list.isEmpty()) {
				subscribers.remove(runId);
			}
		}
	}
}