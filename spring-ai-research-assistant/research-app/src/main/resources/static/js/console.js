const STORAGE_KEY = "ra-api-key";

const wizardSteps = [
  { id: 1, title: "Upload knowledge" },
  { id: 2, title: "Ask your question" },
  { id: 3, title: "Results" },
];

const agentPhases = [
  { key: "GUARDRAILS", label: "Guardrails" },
  { key: "CACHE", label: "Cache" },
  { key: "RESEARCHER", label: "Researcher" },
  { key: "RAG_CORRECT", label: "Corrective RAG" },
  { key: "WRITER", label: "Writer" },
  { key: "REVIEWER", label: "Reviewer" },
  { key: "REVISER", label: "Reviser" },
  { key: "EVAL", label: "Quality score" },
  { key: "HUMAN_APPROVAL", label: "Human approval" },
];

let wizard = { step: 1, uploadOk: false, uploadInfo: null, pollTimer: null, activeRunId: null };
let wfWizard = { step: 1, workflowId: null, pollTimer: null, activeRunId: null };
let runEventSource = null;

const GRAPH_NODE_PHASE = {
  researcher: "RESEARCHER",
  corrective_rag: "RAG_CORRECT",
  writer: "WRITER",
  reviewer: "REVIEWER",
  reviser: "REVISER",
  human_approval: "HUMAN_APPROVAL",
};

/** Graph nodes with no entry in GRAPH_NODE_PHASE. */
const GRAPH_NODE_EXTRA_LABELS = {
  finalize_completed: "Finalizing completed report",
  finalize_partial: "Finalizing partial report",
  finish_no_data: "No grounded data — stopping",
};

const PHASE_ACTIVITY_LABELS = {
  GUARDRAILS: "Checking guardrails",
  CACHE: "Semantic cache lookup",
  RESEARCHER: "Researcher · retrieving knowledge",
  RAG_CORRECT: "Corrective RAG · re-retrieving knowledge",
  WRITER: "Writer · drafting report",
  REVIEWER: "Reviewer · scoring report",
  REVISER: "Reviser · rewriting draft",
  OUTPUT_CHECK: "Output moderation",
  EVAL: "Scoring answer quality",
  HUMAN_APPROVAL: "Awaiting human approval",
  HITL_RESUME: "Human decision recorded — resuming pipeline",
  STARTING: "Starting pipeline",
  DONE: "Pipeline complete",
  FAILED: "Pipeline failed",
};

const PAGE_SUBTITLES = {
  flow: "Upload documents, run the agent pipeline, review results",
  workflow: "Durable runs with audit trail, resume, HITL, and graph chat",
};

const RESULT_STATUS_UI = {
  COMPLETED: { cls: "ok", text: "Pipeline completed" },
  AWAITING_APPROVAL: { cls: "warn", text: "Action needed — approve or reject in the bar above" },
  PARTIAL: { cls: "warn", text: "Partial result — review tabs before publishing" },
  NO_DATA: { cls: "err", text: "No grounded answer from the knowledge base" },
  CACHED: { cls: "idle", text: "Answer served from semantic cache" },
  BLOCKED: { cls: "err", text: "Blocked by guardrails" },
  MODERATED: { cls: "err", text: "Flagged by content moderation" },
};

const MAX_ACTIVITY_LINES = 48;
let cockpitReady = false;
let lastResult = null;
let lastActivityKeyByRun = {};
let lastPolledPhaseByRun = {};
let currentPanel = "flow";
/** Set when status is AWAITING_APPROVAL (buttons read this; DOM id is secondary). */
let hitlApprovalPipelineId = null;
/** @type {'idle'|'running'|'terminal'} */
let cockpitLifecycle = "idle";

const PIPE_STEP_HINTS = {
  RESEARCHER: "Searching your uploaded documents in the knowledge base",
  RAG_CORRECT: "Re-fetching documents after rejection or reviewer feedback",
  WRITER: "Turning research notes into a readable report",
  REVISER: "Editing the draft based on reviewer feedback",
  REVIEWER: "Checking quality, grounding, and score",
  HUMAN_APPROVAL: "Waiting for you in the yellow approval bar",
  GUARDRAILS: "Safety checks on your question",
  CACHE: "Checking for a recent similar answer",
  EVAL: "Scoring answer quality",
  OUTPUT_CHECK: "Final checks before showing results",
  HITL_RESUME: "Applying your approve/reject decision",
};

function apiKey() {
  return document.getElementById("apiKey").value.trim();
}

function adminHeaders() {
  const key = apiKey();
  return key ? { "X-API-Key": key } : {};
}

async function api(path, options = {}) {
  const headers = { ...adminHeaders(), ...(options.headers || {}) };
  if (options.body && !(options.body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(path, { ...options, headers });
  const text = await res.text();
  let data;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  if (!res.ok) {
    const msg = data?.message || data?.error || res.statusText;
    throw new Error(`${res.status}: ${msg}`);
  }
  return data;
}

function toast(msg, isErr = false) {
  let el = document.getElementById("toast");
  if (!el) {
    el = document.createElement("div");
    el.id = "toast";
    el.className = "toast";
    document.body.appendChild(el);
  }
  el.textContent = msg;
  el.classList.toggle("err", isErr);
  el.classList.add("show");
  setTimeout(() => el.classList.remove("show"), 4500);
}

function initRunCockpit() {
  if (cockpitReady) return;
  const track = document.getElementById("globalAgentTrack");
  if (!track) return;
  track.innerHTML = agentPhases.map((a) =>
    `<div class="agent" data-agent="${a.key}" title="${a.label}">${a.label}</div>`
  ).join("");
  cockpitReady = true;
}

function showRunCockpit(visible) {
  const el = document.getElementById("runCockpit");
  if (el) el.hidden = !visible;
}

function setRunStatusPill(mode, text) {
  const pill = document.getElementById("runStatusPill");
  if (!pill) return;
  pill.className = `status-pill ${mode}`;
  pill.textContent = text;
}

function updateRunMeta(runId, phaseLabel) {
  const line = document.getElementById("runMetaLine");
  if (!line) return;
  line.textContent = runId
    ? `Run ${runId}${phaseLabel ? ` · ${phaseLabel}` : ""}`
    : (phaseLabel || "No active run");
}

function activityLabelForPhase(phase, phaseLabel) {
  if (phaseLabel) return phaseLabel;
  return PHASE_ACTIVITY_LABELS[phase] || phase;
}

function activityLabelForGraphNode(graphNode) {
  const phase = GRAPH_NODE_PHASE[graphNode];
  if (phase) return activityLabelForPhase(phase);
  return GRAPH_NODE_EXTRA_LABELS[graphNode] || `Graph node · ${graphNode}`;
}

function appendActivity(message, dedupeKey) {
  const ul = document.getElementById("activityLog");
  if (!ul || !message) return;
  const key = dedupeKey || message;
  if (lastActivityKeyByRun._global === key) return;
  lastActivityKeyByRun._global = key;
  const li = document.createElement("li");
  const t = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" });
  li.textContent = `${t}  ${message}`;
  ul.prepend(li);
  while (ul.children.length > MAX_ACTIVITY_LINES) {
    ul.removeChild(ul.lastChild);
  }
}

function appendActivityForRun(runId, message, dedupeKey) {
  if (!runId) {
    appendActivity(message, dedupeKey);
    return;
  }
  const key = dedupeKey || `${runId}:${message}`;
  if (lastActivityKeyByRun[runId] === key) return;
  lastActivityKeyByRun[runId] = key;
  appendActivity(message, `_run_${runId}_${key}`);
}

function setCockpitModeBadge() {
  const el = document.getElementById("cockpitModeBadge");
  if (!el) return;
  if (currentPanel === "workflow" && wfWizard.workflowId) {
    el.textContent = `Workflow #${wfWizard.workflowId}`;
  } else if (currentPanel === "workflow") {
    el.textContent = "Tracked workflow";
  } else {
    el.textContent = "Quick run";
  }
}

function setPipeStepHint(phaseKey) {
  const el = document.getElementById("pipeStepHint");
  if (!el) return;
  const hint = PIPE_STEP_HINTS[phaseKey];
  if (cockpitLifecycle !== "running" || !hint) {
    el.hidden = true;
    el.textContent = "";
    return;
  }
  el.hidden = false;
  el.textContent = hint;
}

function setCockpitLiveLine(text) {
  if (cockpitLifecycle !== "running") return;
  const banner = document.getElementById("runBanner");
  const liveEl = document.getElementById("agentLiveLabel");
  if (banner) banner.hidden = false;
  if (liveEl && text) liveEl.textContent = text;
}

function markAgentsTerminalComplete() {
  document.querySelectorAll("#globalAgentTrack .agent").forEach((el) => {
    el.classList.remove("live");
    el.classList.add("done");
  });
  document.querySelectorAll(".pipeline-map .node").forEach((node) => {
    node.classList.remove("live-pipe");
    node.classList.add("done-pipe");
  });
}

function setCockpitTerminal({ pillMode, pillText, runId, metaText, phaseKey, allDone }) {
  cockpitLifecycle = "terminal";
  const banner = document.getElementById("runBanner");
  if (banner) banner.hidden = true;
  const liveEl = document.getElementById("agentLiveLabel");
  if (liveEl) liveEl.textContent = "";
  setPipeStepHint(null);
  setRunStatusPill(pillMode, pillText);
  updateRunMeta(runId, metaText);
  if (allDone) {
    markAgentsTerminalComplete();
  } else if (phaseKey) {
    highlightAgentPhase(phaseKey, { updateLive: false });
  }
}

function applyRunStreamEvent(data) {
  if (!data) return;
  const runId = data.runId;
  if (data.terminalKind) {
    const modes = { complete: "ok", awaiting_approval: "warn", failed: "err" };
    setCockpitTerminal({
      pillMode: modes[data.terminalKind] || "idle",
      pillText: data.message || data.terminalKind,
      runId: runId || activeRunIdForPanel(),
      metaText: data.message || "Finished",
      allDone: data.terminalKind === "complete",
      phaseKey: data.terminalKind === "awaiting_approval" ? "HUMAN_APPROVAL" : null,
    });
    appendActivityForRun(runId, data.message || data.terminalKind, `${runId}:terminal:${data.terminalKind}`);
    return;
  }
  if (cockpitLifecycle !== "running") return;
  if (data.phase) {
    const label = activityLabelForPhase(data.phase, data.phaseLabel);
    highlightAgentPhase(data.phase, { liveText: label });
    updateRunMeta(runId || wizard.activeRunId || wfWizard.activeRunId, label);
    appendActivityForRun(runId, label, `${runId}:phase:${data.phase}`);
  }
  if (data.graphNode) {
    const mapped = GRAPH_NODE_PHASE[data.graphNode];
    if (mapped) highlightAgentPhase(mapped, { liveText: activityLabelForGraphNode(data.graphNode) });
    const label = activityLabelForGraphNode(data.graphNode);
    appendActivityForRun(runId, label, `${runId}:node:${data.graphNode}`);
  }
}

function highlightPipelineMap(phaseKey) {
  const map = {
    RESEARCHER: "researcher",
    RAG_CORRECT: "researcher",
    WRITER: "writer",
    REVISER: "writer",
    REVIEWER: "reviewer",
    HUMAN_APPROVAL: "hitl",
  };
  const active = map[phaseKey];
  document.querySelectorAll(".pipeline-map .node").forEach((node) => {
    const key = node.dataset.pipe;
    node.classList.remove("live-pipe", "done-pipe");
    if (!active) return;
    const order = ["researcher", "writer", "reviewer", "hitl"];
    const ai = order.indexOf(active);
    const ni = order.indexOf(key);
    if (ni < ai) node.classList.add("done-pipe");
    if (key === active) node.classList.add("live-pipe");
  });
}

function beginRunUi(runId, label) {
  cockpitLifecycle = "running";
  initRunCockpit();
  showRunCockpit(true);
  setCockpitModeBadge();
  setRunStatusPill("live", "Running");
  updateRunMeta(runId, label || "Starting…");
  setCockpitLiveLine(label || "Starting…");
  setPipeStepHint("GUARDRAILS");
  appendActivityForRun(runId, `Run ${runId} started`, `${runId}:started`);
  appendActivityForRun(runId, "Checking guardrails", `${runId}:phase:GUARDRAILS`);
}

function endRunUi(kind, message) {
  const modes = { complete: "ok", awaiting_approval: "warn", failed: "err" };
  setCockpitTerminal({
    pillMode: modes[kind] || "idle",
    pillText: message || (kind === "complete" ? "Finished" : kind),
    runId: activeRunIdForPanel(),
    metaText: message || "Finished",
    allDone: kind === "complete",
    phaseKey: kind === "awaiting_approval" ? "HUMAN_APPROVAL" : null,
  });
  if (message) appendActivity(message);
}

function showIdleCockpit(hint) {
  cockpitLifecycle = "idle";
  initRunCockpit();
  showRunCockpit(true);
  setCockpitModeBadge();
  const banner = document.getElementById("runBanner");
  if (banner) banner.hidden = true;
  highlightAgentPhase("STARTING");
  highlightPipelineMap(null);
  const liveEl = document.getElementById("agentLiveLabel");
  if (liveEl) liveEl.textContent = hint || "";
  setRunStatusPill("idle", "Ready");
  updateRunMeta(null, hint || "Start a run to see live agents");
}

function clearRunBannerAndAgents() {
  cockpitLifecycle = "idle";
  const banner = document.getElementById("runBanner");
  if (banner) banner.hidden = true;
  highlightAgentPhase("STARTING", { updateLive: false });
  highlightPipelineMap(null);
  setPipeStepHint(null);
  const liveEl = document.getElementById("agentLiveLabel");
  if (liveEl) liveEl.textContent = "";
  setRunStatusPill("idle", "Idle");
  updateRunMeta(null);
  showRunCockpit(false);
  const log = document.getElementById("activityLog");
  if (log) log.innerHTML = "";
}

function finishRunCockpit(result, runId) {
  showRunCockpit(true);
  setCockpitModeBadge();
  const st = result?.status;
  if (st === "AWAITING_APPROVAL") {
    setCockpitTerminal({
      pillMode: "warn",
      pillText: "Needs your approval",
      runId,
      metaText: "Waiting for you",
      phaseKey: "HUMAN_APPROVAL",
    });
  } else if (st === "COMPLETED" || st === "CACHED") {
    setCockpitTerminal({
      pillMode: "ok",
      pillText: RESULT_STATUS_UI[st]?.text || "Complete",
      runId,
      metaText: "Complete",
      allDone: true,
    });
  } else if (st) {
    const ui = RESULT_STATUS_UI[st];
    const failed = st === "NO_DATA" || st === "BLOCKED" || st === "MODERATED";
    setCockpitTerminal({
      pillMode: failed ? "err" : "warn",
      pillText: ui?.text || st,
      runId,
      metaText: ui?.text || st,
      allDone: !failed && st === "PARTIAL",
      phaseKey: failed ? "REVIEWER" : null,
    });
  }
}

function hideHitlPanel() {
  hitlApprovalPipelineId = null;
  const panel = document.getElementById("hitlPanel");
  if (panel) panel.hidden = true;
}

function parseReviewMetrics(reviewJson) {
  if (!reviewJson || typeof reviewJson !== "string") return null;
  try {
    const o = JSON.parse(reviewJson);
    const score = o.overallScore ?? o.overall_score ?? o.score;
    const verdict = o.verdict || o.decision;
    return { score, verdict };
  } catch {
    return null;
  }
}

function setHitlBusy(busy) {
  const line = document.getElementById("hitlBusyLine");
  const panel = document.getElementById("hitlPanel");
  if (line) line.hidden = !busy;
  if (panel) panel.classList.toggle("hitl-busy-state", busy);
}

function updateHitlPanel(data) {
  const panel = document.getElementById("hitlPanel");
  if (!panel) return;
  const id = data?.status === "AWAITING_APPROVAL" ? data.approvalPipelineId : null;
  hitlApprovalPipelineId = id || null;
  if (!id) {
    panel.hidden = true;
    setHitlBusy(false);
    return;
  }
  panel.hidden = false;
  setHitlBusy(false);
  if (cockpitLifecycle !== "running") {
    highlightAgentPhase("HUMAN_APPROVAL", { updateLive: false });
    setRunStatusPill("warn", "Needs your approval");
  }
  const idEl = document.getElementById("hitlPipelineId");
  if (idEl) idEl.textContent = id;
  const excerpt = document.getElementById("hitlExcerpt");
  const report = data.report || data.researchBrief || "";
  if (excerpt) {
    excerpt.textContent = report.length > 600 ? `${report.slice(0, 600)}…` : (report || "—");
  }
  const scoreLine = document.getElementById("hitlScoreLine");
  const evalScore = data.evalScores?.overallScore;
  const review = parseReviewMetrics(data.review);
  const score = review?.score ?? evalScore;
  if (scoreLine) {
    if (score != null && !Number.isNaN(Number(score))) {
      scoreLine.hidden = false;
      scoreLine.textContent = `Reviewer overall score: ${Number(score).toFixed(1)} / 10`
        + (review?.verdict ? ` · ${review.verdict}` : "");
    } else {
      scoreLine.hidden = true;
    }
  }
  const stepTitle = document.querySelector("[data-wf-panel='3'] h2, [data-wizard-panel='3'] h2");
  if (stepTitle) stepTitle.textContent = "Step 3 — Human approval required";
}

function activeRunIdForPanel() {
  return currentPanel === "workflow" ? wfWizard.activeRunId : wizard.activeRunId;
}

function startHitlContinuationUi(approved) {
  const runId = activeRunIdForPanel();
  cockpitLifecycle = "running";
  setHitlBusy(true);
  showRunCockpit(true);
  setRunStatusPill("live", "Running");
  if (approved) {
    appendActivityForRun(runId, "Approved — finalizing report", `${runId}:hitl:approve`);
    highlightAgentPhase("OUTPUT_CHECK", { liveText: "Finalizing report…" });
    setPipeStepHint("OUTPUT_CHECK");
  } else {
    appendActivityForRun(runId, "Rejected — corrective RAG, then writer & reviewer", `${runId}:hitl:reject`);
    highlightAgentPhase("RAG_CORRECT", { liveText: "Corrective RAG · re-retrieving knowledge" });
    setPipeStepHint("RAG_CORRECT");
  }
  if (runId) {
    updateRunMeta(runId, approved ? "Finalizing" : "Corrective RAG");
    openRunEvents(runId);
  }
}

async function pollRunStatusOnly(runId) {
  if (!runId) return;
  try {
    const status = await api(`/api/research/runs/${runId}`);
    if (status.phase && status.phase !== lastPolledPhaseByRun[runId]) {
      lastPolledPhaseByRun[runId] = status.phase;
      const label = activityLabelForPhase(status.phase, status.phaseLabel);
      highlightAgentPhase(status.phase);
      updateRunMeta(runId, label);
      const liveEl = document.getElementById("agentLiveLabel");
      if (liveEl) liveEl.textContent = label;
      appendActivityForRun(runId, label, `${runId}:poll:${status.phase}`);
    }
  } catch {
    /* ignore transient poll errors during HITL */
  }
}

async function submitHitlDecision(pipelineId, approved, extraSummaryLines = [], workflowId = null) {
  const feedbackEl = document.getElementById("hitlFeedback");
  const feedback = feedbackEl?.value?.trim() || "";
  const runId = activeRunIdForPanel();
  startHitlContinuationUi(approved);
  let hitlPollTimer = null;
  if (runId) {
    hitlPollTimer = setInterval(() => pollRunStatusOnly(runId), 450);
  }
  let res;
  try {
    res = await api(`/api/approvals/${pipelineId}/decide`, {
      method: "POST",
      body: JSON.stringify({ approved, feedback }),
    });
  } finally {
    if (hitlPollTimer) clearInterval(hitlPollTimer);
  }
  if (res.error && !res.pipelineStatus) {
    setHitlBusy(false);
    cockpitLifecycle = "terminal";
    toast(res.error, true);
    throw new Error(res.error);
  }
  const approvalStatus = res.approval?.status;
  const pipelineStatus = res.pipelineStatus
    || (approvalStatus === "APPROVED" ? "COMPLETED" : approvalStatus === "REJECTED" ? "PARTIAL" : null)
    || (approved ? "COMPLETED" : "PARTIAL");
  const merged = {
    ...(lastResult || {}),
    status: pipelineStatus,
    report: res.report || res.approval?.report || lastResult?.report,
    approvalPipelineId: pipelineStatus === "AWAITING_APPROVAL" ? (res.approvalPipelineId || null) : null,
  };
  renderResultPanels(merged, extraSummaryLines);
  updateHitlPanel(merged);
  if (feedbackEl) feedbackEl.value = "";
  const stepTitle = document.querySelector("[data-wf-panel='3'] h2, [data-wizard-panel='3'] h2");
  if (stepTitle) {
    stepTitle.textContent = currentPanel === "workflow"
      ? "Step 3 — Results & database audit"
      : "Step 3 — Results";
  }
  if (workflowId) await loadWorkflowAudit(workflowId);
  setHitlBusy(false);
  const effectiveRunId = res.runId || runId;
  finishRunCockpit(merged, effectiveRunId);
  if (pipelineStatus === "AWAITING_APPROVAL") {
    toast("Report revised after rejection — review again and approve or reject");
  } else {
    toast(approved ? "Approved — pipeline finished" : "Rejection loop finished — see results");
  }
}

function hitlPipelineIdFromDom() {
  if (hitlApprovalPipelineId) return hitlApprovalPipelineId;
  const raw = document.getElementById("hitlPipelineId")?.textContent?.trim() || "";
  if (!raw || raw === "—" || raw === "-") return null;
  return raw;
}

function hitlExtraSummaryLines() {
  if (currentPanel === "workflow" && wfWizard.workflowId) {
    return [`Durable workflow ID: ${wfWizard.workflowId} (Postgres audit available)`];
  }
  return [];
}

function hitlWorkflowId() {
  return currentPanel === "workflow" ? wfWizard.workflowId : null;
}

async function runHitlDecision(approved) {
  const panel = document.getElementById("hitlPanel");
  if (!panel || panel.hidden) {
    toast("Human approval bar is hidden — finish the run and open step 3", true);
    return;
  }
  const pipelineId = hitlPipelineIdFromDom();
  if (!pipelineId) {
    toast("No approval id — check GET /api/approvals for a pending pipeline id", true);
    return;
  }
  const approveBtn = document.getElementById("hitlApproveBtn");
  const rejectBtn = document.getElementById("hitlRejectBtn");
  if (approveBtn) approveBtn.disabled = true;
  if (rejectBtn) rejectBtn.disabled = true;
  try {
    await submitHitlDecision(
      pipelineId,
      approved,
      hitlExtraSummaryLines(),
      hitlWorkflowId());
  } catch (err) {
    setHitlBusy(false);
    toast(err.message, true);
  } finally {
    if (approveBtn) approveBtn.disabled = false;
    if (rejectBtn) rejectBtn.disabled = false;
  }
}

function wireHitlButtons() {
  const approve = document.getElementById("hitlApproveBtn");
  const reject = document.getElementById("hitlRejectBtn");
  if (!approve || !reject || approve.dataset.wired) return;
  approve.dataset.wired = "1";
  reject.dataset.wired = "1";
  approve.addEventListener("click", (e) => {
    e.preventDefault();
    e.stopPropagation();
    runHitlDecision(true);
  });
  reject.addEventListener("click", (e) => {
    e.preventDefault();
    e.stopPropagation();
    runHitlDecision(false);
  });
}

function setWfWizardStep(n) {
  const prev = wfWizard.step;
  wfWizard.step = n;
  if (n === 1) {
    stopWfPolling();
    wfWizard.activeRunId = null;
    clearRunBannerAndAgents();
    hideHitlPanel();
  } else if (n === 2 && prev !== 2 && !wfWizard.activeRunId) {
    showIdleCockpit("Start or resume a workflow below");
  }
  document.querySelectorAll(".wizard-nav .wstep").forEach((el) => {
    const s = Number(el.dataset.step);
    el.classList.toggle("active", s === n);
    el.classList.toggle("done", s < n && !(n === 2 && lastResult?.status === "AWAITING_APPROVAL"));
  });
  document.querySelectorAll("[data-wf-panel]").forEach((panel) => {
    panel.hidden = Number(panel.dataset.wfPanel) !== n;
  });
}

function setWizardStep(n) {
  const prev = wizard.step;
  wizard.step = n;
  if (n === 1) {
    stopPolling();
    wizard.activeRunId = null;
    clearRunBannerAndAgents();
    hideHitlPanel();
  } else if (n === 2 && prev !== 2 && !wizard.activeRunId) {
    showIdleCockpit("Run research below to activate the pipeline");
  }
  document.querySelectorAll(".wizard-nav .wstep").forEach((el) => {
    const s = Number(el.dataset.step);
    el.classList.toggle("active", s === n);
    el.classList.toggle("done", s < n);
  });
  document.querySelectorAll("[data-wizard-panel]").forEach((panel) => {
    panel.hidden = Number(panel.dataset.wizardPanel) !== n;
  });
  const nextBtn = document.getElementById("wizardToStep2");
  if (nextBtn) nextBtn.disabled = !wizard.uploadOk;
}

function highlightAgentPhase(phaseKey, opts = {}) {
  const updateLive = opts.updateLive !== false;
  const order = agentPhases.map((p) => p.key);
  let idx = order.indexOf(phaseKey);
  if (phaseKey === "OUTPUT_CHECK" || phaseKey === "DONE") {
    idx = order.length;
  }
  if (phaseKey === "STARTING") idx = -1;
  document.querySelectorAll("#globalAgentTrack .agent, .agent-track .agent").forEach((el, i) => {
    el.classList.remove("live", "done");
    if (idx < 0) return;
    const key = el.dataset.agent || order[i];
    const elIdx = order.indexOf(key);
    if (elIdx >= 0 && elIdx < idx) el.classList.add("done");
    if (key === phaseKey) el.classList.add("live");
  });
  highlightPipelineMap(phaseKey);
  setPipeStepHint(cockpitLifecycle === "running" ? phaseKey : null);
  if (!updateLive) return;
  const label = opts.liveText
    || (agentPhases.find((p) => p.key === phaseKey)?.label
      ? `Now: ${agentPhases.find((p) => p.key === phaseKey).label}`
      : activityLabelForPhase(phaseKey, null));
  setCockpitLiveLine(label || "Running…");
}

function sourceLabel(meta) {
  if (!meta) return "—";
  if (meta.responseSource === "CACHE_HIT" || meta.cacheStatus === "hit") {
    return "Semantic cache (not a fresh pipeline run)";
  }
  return "Knowledge base (pgvector) + multi-agent pipeline";
}

function escapeHtml(s) {
  return String(s)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

/** Lightweight markdown for operator report view (headings, lists, bold, code). */
function renderSimpleMarkdown(text) {
  if (!text) return "<p>—</p>";
  const lines = text.split("\n");
  let html = "";
  let inList = false;
  const flushList = () => {
    if (inList) {
      html += "</ul>";
      inList = false;
    }
  };
  for (const raw of lines) {
    const line = raw.trimEnd();
    if (/^#{1,3}\s+/.test(line)) {
      flushList();
      const level = line.match(/^#+/)[0].length;
      const inner = escapeHtml(line.replace(/^#+\s+/, ""));
      html += `<h${level}>${inner}</h${level}>`;
      continue;
    }
    if (/^[-*]\s+/.test(line)) {
      if (!inList) {
        html += "<ul>";
        inList = true;
      }
      html += `<li>${formatInlineMarkdown(escapeHtml(line.replace(/^[-*]\s+/, "")))}</li>`;
      continue;
    }
    flushList();
    if (!line.trim()) {
      html += "";
      continue;
    }
    html += `<p>${formatInlineMarkdown(escapeHtml(line))}</p>`;
  }
  flushList();
  return html || `<p>${formatInlineMarkdown(escapeHtml(text))}</p>`;
}

function formatInlineMarkdown(escaped) {
  return escaped
    .replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>")
    .replace(/`([^`]+)`/g, "<code>$1</code>");
}

function resultActionHintsHtml(status) {
  const hints = {
    NO_DATA: [
      "Rephrase the question to match wording in your uploaded documents.",
      "Upload more material in step 1, then run again with Fresh run enabled.",
      "Check the Research brief tab — the Researcher may still have partial notes.",
    ],
    CACHED: [
      "This answer came from semantic cache, not a fresh pipeline run.",
      "Enable Fresh run (skip cache) after new uploads.",
    ],
    AWAITING_APPROVAL: [
      "Use the yellow approval bar above to approve or reject the draft.",
      "Reject runs corrective RAG and may ask for your approval again.",
    ],
    PARTIAL: [
      "Review the report and reviewer JSON before sharing externally.",
    ],
    BLOCKED: ["Edit the question to remove blocked content and try again."],
    MODERATED: ["The draft was flagged — adjust sources or question and re-run."],
  };
  const list = hints[status];
  if (!list) return "";
  return `<strong>Suggested next steps</strong><ul>${list.map((l) => `<li>${l}</li>`).join("")}</ul>`;
}

function buildSourceCardHtml(data) {
  const m = data.metadata || {};
  const parts = [];
  if (wizard.uploadInfo) {
    const u = wizard.uploadInfo;
    parts.push(`Knowledge: <strong>${escapeHtml(u.indexedSource)}</strong> (${u.chunks} chunks)`);
  }
  parts.push(`Answer via: ${escapeHtml(sourceLabel(m))}`);
  if (m.modelUsed) parts.push(`Model: ${escapeHtml(m.modelUsed)}`);
  if (m.durationMs != null) parts.push(`Pipeline time: ${m.durationMs} ms`);
  if (m.agentCalls != null) parts.push(`Agent calls: ${m.agentCalls}`);
  return parts.join(" · ");
}

function resultStep3CardHtml({ auditTab }) {
  const auditBtn = auditTab
    ? `<button type="button" class="tab-btn" data-tab="audit">DB audit</button>`
    : "";
  return `
      <div id="resultStatusBanner" class="result-status status-pill idle" hidden>—</div>
      <p class="hint">Read the report below. Other tabs show research notes, reviewer feedback, and technical summary.</p>
      <div class="stats" id="summaryStats"></div>
      <div id="resultSourceCard" class="source-card"></div>
      <div id="resultActionHints" class="action-hints" hidden></div>
      <div class="result-tabs">
        <button type="button" class="tab-btn active" data-tab="report">Report</button>
        <button type="button" class="tab-btn" data-tab="brief">Research brief</button>
        <button type="button" class="tab-btn" data-tab="review">Review</button>
        <button type="button" class="tab-btn" data-tab="info">Run summary</button>
        ${auditBtn}
      </div>
      <div class="report-md out" id="resultReport" data-result-pane="report"></div>
      <pre class="out" id="resultBrief" data-result-pane="brief" hidden></pre>
      <pre class="out" id="resultReview" data-result-pane="review" hidden></pre>
      <pre class="out" id="resultMeta" data-result-pane="info" hidden></pre>`;
}

function formatSummary(data, extraLines = []) {
  const m = data.metadata || {};
  const e = data.evalScores;
  const lines = [];
  extraLines.forEach((l) => lines.push(l));
  lines.push(`Status: ${data.status}`);
  lines.push(`Answer source: ${sourceLabel(m)}`);
  lines.push(`Model (routed): ${m.modelUsed ?? "—"}`);
  lines.push(`Pipeline: ${m.agentCalls ?? 0} agent calls · ${m.durationMs ?? 0} ms`);
  lines.push(`Tokens (this run): ${m.inputTokens ?? 0} in / ${m.outputTokens ?? 0} out · est. $${(m.runCostUsd ?? 0).toFixed(4)}`);
  if (e) {
    lines.push(`Eval — faithfulness ${e.faithfulness}/10 · relevance ${e.relevance}/10 · hallucination-free ${e.hallucinationFree}/10 · overall ${e.overallScore?.toFixed(1)} (${e.verdict})`);
  } else {
    lines.push("Eval: not available for this response");
  }
  if (wizard.uploadInfo) {
    const u = wizard.uploadInfo;
    if (u.duplicate) {
      lines.push(`Step 1: "${u.attemptedFilename}" not indexed (same content as existing document)`);
      lines.push(`Knowledge base source: "${u.indexedSource}" (${u.chunks} chunks)`);
    } else {
      lines.push(`Knowledge base: "${u.indexedSource}" (${u.chunks} chunks ingested in step 1)`);
    }
  }
  return lines.join("\n");
}

function renderResultPanels(data, extraSummaryLines = []) {
  lastResult = data;
  const statusBanner = document.getElementById("resultStatusBanner");
  if (statusBanner && data?.status) {
    const ui = RESULT_STATUS_UI[data.status] || { cls: "idle", text: data.status };
    statusBanner.hidden = false;
    statusBanner.className = `result-status status-pill ${ui.cls}`;
    statusBanner.textContent = ui.text;
  } else if (statusBanner) {
    statusBanner.hidden = true;
  }
  const stats = document.getElementById("summaryStats");
  if (stats) stats.innerHTML = buildStatsHtml(data);
  const sourceCard = document.getElementById("resultSourceCard");
  if (sourceCard) sourceCard.innerHTML = buildSourceCardHtml(data);
  const hintsEl = document.getElementById("resultActionHints");
  if (hintsEl) {
    const h = resultActionHintsHtml(data?.status);
    if (h) {
      hintsEl.hidden = false;
      hintsEl.innerHTML = h;
    } else {
      hintsEl.hidden = true;
      hintsEl.innerHTML = "";
    }
  }
  const reportText = data.report
    || (data.researchBrief && data.status !== "COMPLETED" ? data.researchBrief : null)
    || "(no report — try Research brief tab or re-run with Fresh run checked)";
  const reportEl = document.getElementById("resultReport");
  if (reportEl) {
    if (reportText.startsWith("(")) {
      reportEl.textContent = reportText;
    } else {
      reportEl.innerHTML = renderSimpleMarkdown(reportText);
    }
  }
  const briefEl = document.getElementById("resultBrief");
  if (briefEl) briefEl.textContent = data.researchBrief || data.report || "—";
  const reviewEl = document.getElementById("resultReview");
  if (reviewEl) reviewEl.textContent = data.review || "—";
  const metaEl = document.getElementById("resultMeta");
  if (metaEl) metaEl.textContent = formatSummary(data, extraSummaryLines);
  updateHitlPanel(data);
}

function buildStatsHtml(data) {
  const m = data.metadata || {};
  const e = data.evalScores;
  const src = sourceLabel(m);
  const srcShort = m.responseSource === "CACHE_HIT" ? "Cache" : "Knowledge DB";
  return `
    <div class="stat"><div class="val">${srcShort}</div><div class="lbl" title="${src}">Answer source</div></div>
    <div class="stat"><div class="val">${m.inputTokens ?? 0}+${m.outputTokens ?? 0}</div><div class="lbl">Tokens in+out</div></div>
    <div class="stat"><div class="val">$${(m.runCostUsd ?? 0).toFixed(4)}</div><div class="lbl">Est. cost</div></div>
    <div class="stat"><div class="val">${e ? e.overallScore?.toFixed(1) : "—"}</div><div class="lbl">Eval overall</div></div>`;
}

function showContentTab(tab) {
  document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
  document.querySelectorAll("[data-result-pane]").forEach((p) => {
    p.hidden = p.dataset.resultPane !== tab;
  });
}

function closeRunEvents() {
  if (runEventSource) {
    runEventSource.close();
    runEventSource = null;
  }
}

function openRunEvents(runId) {
  if (!runId || typeof EventSource === "undefined") return;
  closeRunEvents();
  runEventSource = new EventSource(`/api/research/runs/${runId}/events`);
  const handleAgent = (ev) => {
    try {
      applyRunStreamEvent(JSON.parse(ev.data));
    } catch {
      /* ignore malformed event */
    }
  };
  runEventSource.addEventListener("phase", handleAgent);
  runEventSource.addEventListener("graph_node", handleAgent);
  runEventSource.addEventListener("terminal", handleAgent);
  runEventSource.onerror = () => {
    if (runEventSource?.readyState === EventSource.CLOSED) closeRunEvents();
  };
}

/** SSE + status polling used by Research flow and Workflow panels. */
async function startRunPolling(runId, { stopPolling, onComplete, onlyIfActive, onPollError }) {
  const opts = { stopPolling, onComplete, onlyIfActive };
  await pollRun(runId, opts);
  return setInterval(() => {
    pollRun(runId, opts).catch(onPollError);
  }, 600);
}

function stopPolling() {
  if (wizard.pollTimer) {
    clearInterval(wizard.pollTimer);
    wizard.pollTimer = null;
  }
  closeRunEvents();
}

function stopWfPolling() {
  if (wfWizard.pollTimer) {
    clearInterval(wfWizard.pollTimer);
    wfWizard.pollTimer = null;
  }
  closeRunEvents();
}

async function pollRun(runId, opts = {}) {
  const status = await api(`/api/research/runs/${runId}`);
  if (opts.onlyIfActive) {
    if (currentPanel === "workflow" && wfWizard.activeRunId && wfWizard.activeRunId !== runId) return;
    if (currentPanel === "flow" && wizard.activeRunId && wizard.activeRunId !== runId) return;
  }
  const isActiveRun =
    (currentPanel === "workflow" && wfWizard.activeRunId === runId)
    || (currentPanel === "flow" && wizard.activeRunId === runId);
  if (isActiveRun && !status.complete) {
    initRunCockpit();
    showRunCockpit(true);
    setRunStatusPill("live", "Running");
    const phaseLabel = activityLabelForPhase(status.phase, status.phaseLabel);
    updateRunMeta(runId, phaseLabel);
    highlightAgentPhase(status.phase);
    const banner = document.getElementById("runBanner");
    if (banner) {
      banner.hidden = false;
      document.getElementById("agentLiveLabel").textContent = phaseLabel;
    }
    if (status.phase && status.phase !== lastPolledPhaseByRun[runId]) {
      lastPolledPhaseByRun[runId] = status.phase;
      appendActivityForRun(runId, phaseLabel, `${runId}:poll:${status.phase}`);
    }
  }
  if (!status.complete) return;

  if (opts.stopPolling) opts.stopPolling();
  if (opts.onComplete) {
    opts.onComplete(status);
    return;
  }

  stopPolling();
  document.getElementById("runResearchBtn").disabled = false;
  if (status.error) {
    toast(status.error, true);
    document.getElementById("runBanner").hidden = true;
    return;
  }
  setWizardStep(3);
  renderResultPanels(status.result);
  document.getElementById("runBanner").hidden = true;
  if (status.result?.status === "NO_DATA") {
    toast("No grounded answer — wording may not match chunks; check Report/Brief or lower-bar uploads.");
    showContentTab("report");
  } else if (status.result?.status === "CACHED") {
    toast("Answer from semantic cache — enable Fresh run if you just uploaded new files.");
    showContentTab("report");
  } else if (status.result?.status === "BLOCKED" || status.result?.status === "MODERATED") {
    toast(status.result.error || status.result.status, true);
  } else if (status.result?.status === "AWAITING_APPROVAL") {
    const id = status.result.approvalPipelineId;
    toast(id
      ? `Waiting for human approval — pipeline ${id}. Use GET /api/approvals then POST /api/approvals/${id}/decide`
      : "Waiting for human approval — see /api/approvals");
    showContentTab("report");
  } else {
    toast("Research complete");
  }
}

async function loadWorkflowAudit(workflowId) {
  const pre = document.getElementById("wfAuditOut");
  if (!pre || !workflowId) {
    if (pre) pre.textContent = "—";
    return;
  }
  try {
    const trail = await api(`/api/workflow/${workflowId}/audit`);
    pre.textContent = JSON.stringify(trail, null, 2);
  } catch (e) {
    pre.textContent = e.message;
  }
}

function mountGetStarted() {
  currentPanel = "start";
  document.getElementById("pageTitle").textContent = "Get started";
  const sub = document.getElementById("pageSubtitle");
  if (sub) sub.textContent = "Choose quick Q&A or a tracked workflow";
  stopPolling();
  stopWfPolling();
  clearRunBannerAndAgents();
  document.getElementById("panels").innerHTML = `
    <div class="card">
      <h2>What do you want to do?</h2>
      <p class="hint">Both paths use the same knowledge base and agent pipeline. The difference is whether you need a durable workflow ID and audit trail.</p>
      <div class="landing-choices">
        <div class="landing-card">
          <h3>Ask a question</h3>
          <p>Upload a document, ask a question, get a report. Best for quick research and demos.</p>
          <button type="button" class="btn" id="landGoFlow">Open quick run →</button>
        </div>
        <div class="landing-card">
          <h3>Tracked workflow</h3>
          <p>Same pipeline with Postgres audit, resume from checkpoint, and graph-state chat.</p>
          <button type="button" class="btn secondary" id="landGoWf">Open workflow →</button>
        </div>
      </div>
      <p style="margin-top:1rem"><a href="/help.html" class="link-muted">Read the operator guide</a></p>
    </div>`;
  document.getElementById("landGoFlow").onclick = () => {
    document.querySelector('#nav button[data-panel="flow"]')?.click();
  };
  document.getElementById("landGoWf").onclick = () => {
    document.querySelector('#nav button[data-panel="workflow"]')?.click();
  };
}

function mountFlow() {
  currentPanel = "flow";
  document.getElementById("pageTitle").textContent = "Research flow";
  const sub = document.getElementById("pageSubtitle");
  if (sub) sub.textContent = PAGE_SUBTITLES.flow;
  stopWfPolling();
  const root = document.getElementById("panels");

  root.innerHTML = `
    <nav class="wizard-nav" aria-label="Steps">
      ${wizardSteps.map((s) => `
        <div class="wstep" data-step="${s.id}">
          <span class="wnum">${s.id}</span>
          <span class="wtitle">${s.title}</span>
        </div>`).join("")}
    </nav>

    <div class="card" data-wizard-panel="1">
      <h2>Step 1 — Add knowledge</h2>
      <ol class="instr">
        <li>Choose a PDF, DOCX, or TXT file from your machine.</li>
        <li>Click <strong>Upload</strong> and wait for confirmation (chunks are stored in pgvector).</li>
        <li>When upload succeeds, continue to step 2 to ask questions grounded in that content.</li>
      </ol>
      <label class="field-label" for="kbFile">Document</label>
      <input type="file" id="kbFile" accept=".pdf,.doc,.docx,.txt,.md" />
      <button class="btn" id="kbUploadBtn" style="margin-top:0.75rem">Upload to knowledge base</button>
      <p id="uploadStatus" class="hint">No file uploaded yet.</p>
      <button class="btn secondary" id="wizardToStep2" disabled style="margin-top:1rem">Continue to step 2 →</button>
    </div>

    <div class="card" data-wizard-panel="2" hidden>
      <h2>Step 2 — Ask a question</h2>
      <details class="fold fold-compact">
        <summary>What happens when you run?</summary>
        <ol class="instr">
          <li>Guardrails and optional semantic cache</li>
          <li><strong>Researcher</strong> (RAG) → <strong>Writer</strong> → <strong>Reviewer</strong></li>
          <li>Revision or corrective RAG loops if needed; human approval when score is low (dev: always)</li>
        </ol>
      </details>
      <textarea id="question" rows="3" placeholder="e.g. What is system prompt design and why does it matter?"></textarea>
      <label style="display:flex;gap:0.4rem;align-items:center;margin:0.75rem 0;font-size:0.85rem;color:var(--muted)">
        <input type="checkbox" id="skipCache" checked /> Fresh run (skip semantic cache — recommended after upload)
      </label>
      <p class="run-hint-bar">Agent progress appears in the <strong>Multi-agent pipeline</strong> panel above while the run is active.</p>
      <button class="btn" id="runResearchBtn">Run research</button>
      <button class="btn secondary" id="wizardBack1" style="margin-left:0.5rem">← Back</button>
    </div>

    <div class="card" data-wizard-panel="3" hidden>
      <h2>Step 3 — Results</h2>
      ${resultStep3CardHtml({ auditTab: false })}
      <button class="btn secondary" id="wizardRestart" style="margin-top:1rem">Start new question</button>
    </div>
  `;

  bindFlow();
  setWizardStep(1);
}

function bindFlow() {
  document.getElementById("kbUploadBtn").onclick = async () => {
    const file = document.getElementById("kbFile").files[0];
    if (!file) return toast("Choose a file first", true);
    const btn = document.getElementById("kbUploadBtn");
    btn.disabled = true;
    document.getElementById("uploadStatus").textContent = "Uploading…";
    const fd = new FormData();
    fd.append("file", file);
    fd.append("category", "general");
    try {
      const r = await api("/api/documents/upload", { method: "POST", body: fd });
      wizard.uploadOk = true;
      const chunks = r.chunksInKnowledgeBase ?? r.chunksCreated;
      wizard.uploadInfo = {
        attemptedFilename: r.attemptedFilename || file.name,
        indexedSource: r.indexedSource || r.existingSource || file.name,
        chunks,
        duplicate: !!r.duplicate,
      };
      if (r.duplicate) {
        document.getElementById("uploadStatus").textContent =
          `✓ Already in knowledge base — same content as "${r.existingSource}" (${chunks} chunks). Continue to step 2.`;
        toast("Duplicate content — skipped re-indexing");
      } else {
        document.getElementById("uploadStatus").textContent =
          `✓ Success — ${r.chunksCreated} chunks indexed from "${file.name}". You can continue to step 2.`;
        toast("Upload successful");
      }
      document.getElementById("wizardToStep2").disabled = false;
    } catch (e) {
      wizard.uploadOk = false;
      document.getElementById("uploadStatus").textContent = `Upload failed: ${e.message}`;
      toast(e.message, true);
    } finally {
      btn.disabled = false;
    }
  };

  document.getElementById("wizardToStep2").onclick = () => setWizardStep(2);
  document.getElementById("wizardBack1").onclick = () => setWizardStep(1);
  document.getElementById("wizardRestart").onclick = () => {
    stopPolling();
    wizard.activeRunId = null;
    hideHitlPanel();
    lastResult = null;
    const log = document.getElementById("activityLog");
    if (log) log.innerHTML = "";
    setWizardStep(2);
    document.getElementById("question").value = "";
    const t = document.querySelector("[data-wizard-panel='3'] h2");
    if (t) t.textContent = "Step 3 — Results";
  };

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.onclick = () => showContentTab(btn.dataset.tab);
  });

  document.getElementById("runResearchBtn").onclick = async () => {
    const question = document.getElementById("question").value.trim();
    if (question.length < 5) return toast("Enter a question with at least 5 characters", true);
    if (!wizard.uploadOk) return toast("Complete step 1 (upload) first", true);

    stopPolling();
    wizard.activeRunId = null;
    hideHitlPanel();
    const btn = document.getElementById("runResearchBtn");
    btn.disabled = true;
    const onResearchDone = async (status) => {
      if (wizard.activeRunId !== status.runId) return;
      stopPolling();
      btn.disabled = false;
      if (status.error) {
        endRunUi("failed", status.error);
        toast(status.error, true);
        return;
      }
      setWizardStep(3);
      renderResultPanels(status.result);
      finishRunCockpit(status.result, status.runId);
      if (status.result?.status === "AWAITING_APPROVAL") {
        toast("Approve or reject in the yellow bar above");
      } else {
        if (status.result?.status !== "AWAITING_APPROVAL") hideHitlPanel();
        toast(status.result?.status === "NO_DATA"
          ? "No grounded answer — check Report/Brief"
          : "Research complete");
      }
    };

    try {
      const { runId } = await api("/api/research/runs", {
        method: "POST",
        body: JSON.stringify({ question, skipCache: document.getElementById("skipCache").checked }),
      });
      wizard.activeRunId = runId;
      beginRunUi(runId, "Guardrails…");
      openRunEvents(runId);
      wizard.pollTimer = await startRunPolling(runId, {
        stopPolling,
        onComplete: onResearchDone,
        onlyIfActive: true,
        onPollError: (e) => {
          stopPolling();
          btn.disabled = false;
          toast(e.message, true);
        },
      });
    } catch (e) {
      btn.disabled = false;
      document.getElementById("runBanner").hidden = true;
      toast(e.message, true);
    }
  };
}

function mountWorkflow() {
  currentPanel = "workflow";
  document.getElementById("pageTitle").textContent = "Workflow";
  const sub = document.getElementById("pageSubtitle");
  if (sub) sub.textContent = PAGE_SUBTITLES.workflow;
  stopPolling();
  stopWfPolling();

  document.getElementById("panels").innerHTML = `
    <nav class="wizard-nav" aria-label="Workflow steps">
      <div class="wstep" data-step="1"><span class="wnum">1</span><span class="wtitle">Understand workflow</span></div>
      <div class="wstep" data-step="2"><span class="wnum">2</span><span class="wtitle">Start or resume</span></div>
      <div class="wstep" data-step="3"><span class="wnum">3</span><span class="wtitle">Results &amp; audit</span></div>
    </nav>

    <div class="card" data-wf-panel="1">
      <h2>Step 1 — What is a durable workflow?</h2>
      <ol class="instr">
        <li>A <strong>workflow</strong> is the same Researcher → Writer → Reviewer pipeline as Research flow, but every state change is saved in <strong>PostgreSQL</strong> with an audit trail.</li>
        <li>Use this when you need a <strong>workflow ID</strong> for compliance, debugging, or resuming after a crash (resume continues from the last LangGraph checkpoint when one exists).</li>
        <li>Load documents first under <strong>Research flow</strong> step 1 so the knowledge base has content.</li>
      </ol>
      <button class="btn" id="wfToStep2">Continue to step 2 →</button>
    </div>

    <div class="card" data-wf-panel="2" hidden>
      <h2>Step 2 — Run durable workflow</h2>
      <details class="fold fold-compact" open>
        <summary>How this differs from Research flow</summary>
        <ol class="instr">
          <li>Same agent graph, but every step is persisted with a <strong>workflow ID</strong> and Postgres audit.</li>
          <li><strong>Human approval</strong> and <strong>corrective RAG</strong> loops are resumable via LangGraph checkpoints.</li>
          <li>Use <strong>Resume</strong> only for interrupted runs — not after approval or completion.</li>
        </ol>
      </details>
      <label class="field-label" for="wfQuestion">Question</label>
      <textarea id="wfQuestion" rows="3" placeholder="Same question style as Research flow…"></textarea>
      <label style="display:flex;gap:0.4rem;align-items:center;margin:0.75rem 0;font-size:0.85rem;color:var(--muted)">
        <input type="checkbox" id="wfSkipCache" checked /> Fresh run (skip semantic cache)
      </label>
      <div class="grid-2" style="margin-top:0.5rem">
        <div>
          <label class="field-label" for="wfWorkflowId">Workflow ID (resume)</label>
          <input type="number" id="wfWorkflowId" placeholder="e.g. 12" />
          <p class="hint" id="wfResumeHint"></p>
        </div>
        <div style="display:flex;align-items:flex-end;gap:0.5rem">
          <button class="btn secondary" id="wfResumeBtn">Resume workflow</button>
        </div>
      </div>
      <p class="run-hint-bar">Live agents and activity log appear in <strong>Multi-agent pipeline</strong> above.</p>
      <button class="btn" id="wfStartBtn">Start workflow</button>
      <button class="btn secondary" id="wfBack1" style="margin-left:0.5rem">← Back</button>
    </div>

    <div class="card" data-wf-panel="3" hidden>
      <h2>Step 3 — Results &amp; database audit</h2>
      <p class="hint">Workflow <strong id="wfIdLabel">—</strong></p>
      ${resultStep3CardHtml({ auditTab: true })}
      <pre class="out" id="wfAuditOut" data-result-pane="audit" hidden>—</pre>
      <details class="fold" style="margin-top:1rem">
        <summary>Chat about this workflow (graph state)</summary>
        <p class="hint">Uses LangGraph checkpoint: brief, report, reviewer notes, and KB context for workflow
          <strong id="wfChatIdLabel">—</strong>.</p>
        <textarea id="wfGraphChatInput" rows="2" placeholder="e.g. Summarize the main gap the reviewer found"></textarea>
        <button type="button" class="btn secondary" id="wfGraphChatBtn" style="margin-top:0.5rem">Send</button>
        <pre class="out" id="wfGraphChatOut" style="margin-top:0.5rem;max-height:160px">—</pre>
      </details>
      <button class="btn secondary" id="wfNewRun" style="margin-top:1rem">New workflow run</button>
    </div>
  `;

  bindWorkflow();
  setWfWizardStep(1);
}

function bindWorkflow() {
  document.getElementById("wfGraphChatBtn").onclick = async () => {
    const msg = document.getElementById("wfGraphChatInput")?.value?.trim();
    if (!msg) return toast("Enter a message", true);
    if (!wfWizard.workflowId) return toast("No workflow ID yet", true);
    const out = document.getElementById("wfGraphChatOut");
    const btn = document.getElementById("wfGraphChatBtn");
    btn.disabled = true;
    if (out) out.textContent = "Thinking…";
    try {
      const res = await api(`/api/conversation/workflow/${wfWizard.workflowId}`, {
        method: "POST",
        body: JSON.stringify({ message: msg }),
      });
      if (out) out.textContent = res.response || "—";
    } catch (e) {
      if (out) out.textContent = e.message;
      toast(e.message, true);
    } finally {
      btn.disabled = false;
    }
  };

  document.getElementById("wfToStep2").onclick = () => setWfWizardStep(2);
  document.getElementById("wfBack1").onclick = () => setWfWizardStep(1);
  document.getElementById("wfNewRun").onclick = () => {
    stopWfPolling();
    wfWizard.activeRunId = null;
    hideHitlPanel();
    lastResult = null;
    setWfWizardStep(2);
    document.getElementById("wfQuestion").value = "";
    const t = document.querySelector("[data-wf-panel='3'] h2");
    if (t) t.textContent = "Step 3 — Results & database audit";
  };

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.onclick = () => {
      showContentTab(btn.dataset.tab);
      if (btn.dataset.tab === "audit" && wfWizard.workflowId) {
        loadWorkflowAudit(wfWizard.workflowId);
      }
    };
  });

  async function beginPoll(workflowId, runId) {
      wfWizard.workflowId = workflowId;
      setCockpitModeBadge();
      document.getElementById("wfWorkflowId").value = workflowId;
    const onDone = async (status) => {
      if (wfWizard.activeRunId !== runId) return;
      stopWfPolling();
      document.getElementById("wfStartBtn").disabled = false;
      document.getElementById("wfResumeBtn").disabled = false;
      if (status.error) {
        endRunUi("failed", status.error);
        toast(status.error, true);
        return;
      }
      document.getElementById("wfIdLabel").textContent = workflowId;
      const chatLbl = document.getElementById("wfChatIdLabel");
      if (chatLbl) chatLbl.textContent = workflowId;
      const extra = [
        `Durable workflow ID: ${workflowId} (Postgres audit available)`,
        "DB state: see Audit tab",
      ];
      setWfWizardStep(3);
      renderResultPanels(status.result, extra);
      await loadWorkflowAudit(workflowId);
      showContentTab("report");
      finishRunCockpit(status.result, runId);
      if (status.result?.status === "AWAITING_APPROVAL") {
        toast("Approve or reject in the yellow bar above");
      } else {
        toast("Workflow complete");
        hideHitlPanel();
      }
    };

    wfWizard.pollTimer = await startRunPolling(runId, {
      stopPolling: stopWfPolling,
      onComplete: onDone,
      onlyIfActive: true,
      onPollError: (e) => {
        stopWfPolling();
        document.getElementById("wfStartBtn").disabled = false;
        document.getElementById("wfResumeBtn").disabled = false;
        toast(e.message, true);
      },
    });
  }

  document.getElementById("wfStartBtn").onclick = async () => {
    const question = document.getElementById("wfQuestion").value.trim();
    if (question.length < 5) return toast("Enter a question with at least 5 characters", true);
    stopWfPolling();
    wfWizard.activeRunId = null;
    hideHitlPanel();
    document.getElementById("wfStartBtn").disabled = true;
    document.getElementById("wfResumeBtn").disabled = true;
    try {
      const { workflowId, runId } = await api("/api/workflow/runs", {
        method: "POST",
        body: JSON.stringify({
          question,
          skipCache: document.getElementById("wfSkipCache").checked,
        }),
      });
      wfWizard.activeRunId = runId;
      beginRunUi(runId, "Workflow starting…");
      openRunEvents(runId);
      await beginPoll(workflowId, runId);
    } catch (e) {
      document.getElementById("wfStartBtn").disabled = false;
      document.getElementById("wfResumeBtn").disabled = false;
      document.getElementById("runBanner").hidden = true;
      toast(e.message, true);
    }
  };

  async function refreshWorkflowResumeHint() {
    const id = document.getElementById("wfWorkflowId").value.trim();
    const hint = document.getElementById("wfResumeHint");
    const resumeBtn = document.getElementById("wfResumeBtn");
    if (!id) {
      hint.textContent = "";
      resumeBtn.disabled = false;
      return;
    }
    try {
      const data = await api(`/api/workflow/${id}`);
      const state = data.workflow?.currentState;
      if (state === "PENDING_APPROVAL") {
        hint.textContent = "Waiting for your approval — open Step 3 (Results) and use the yellow bar above.";
        resumeBtn.disabled = true;
      } else if (state === "COMPLETED") {
        hint.textContent = "This workflow already finished — Start workflow creates a new ID. Resume is only for interrupted runs.";
        resumeBtn.disabled = true;
      } else if (state === "FAILED" || state === "RESEARCHING" || state === "WRITING" || state === "REVIEWING") {
        hint.textContent = "State: " + state + ". Resume continues from the LangGraph checkpoint when one exists.";
        resumeBtn.disabled = false;
      } else {
        hint.textContent = state ? "State: " + state + "." : "";
        resumeBtn.disabled = !data.workflow?.currentState || state === "CREATED";
      }
    } catch {
      hint.textContent = "";
      resumeBtn.disabled = false;
    }
  }

  document.getElementById("wfWorkflowId").addEventListener("change", refreshWorkflowResumeHint);
  document.getElementById("wfWorkflowId").addEventListener("blur", refreshWorkflowResumeHint);

  document.getElementById("wfResumeBtn").onclick = async () => {
    const id = document.getElementById("wfWorkflowId").value;
    if (!id) return toast("Enter a workflow ID to resume", true);
    stopWfPolling();
    hideHitlPanel();
    document.getElementById("wfStartBtn").disabled = true;
    document.getElementById("wfResumeBtn").disabled = true;
    try {
      const { workflowId, runId } = await api(`/api/workflow/${id}/resume-run`, { method: "POST" });
      wfWizard.activeRunId = runId;
      beginRunUi(runId, "Resuming from checkpoint…");
      document.getElementById("wfQuestion").value = (await api(`/api/workflow/${workflowId}`)).workflow?.question || "";
      openRunEvents(runId);
      await beginPoll(workflowId, runId);
    } catch (e) {
      document.getElementById("wfStartBtn").disabled = false;
      await refreshWorkflowResumeHint();
      toast(e.message, true);
    }
  };
}

function initNav() {
  const nav = document.getElementById("nav");
  nav.innerHTML = "";
  [
    { id: "start", label: "Get started", sub: "Pick your path", mount: mountGetStarted },
    { id: "flow", label: "Ask a question", sub: "Quick KB Q&A", mount: mountFlow },
    { id: "workflow", label: "Tracked workflow", sub: "Audit · resume · chat", mount: mountWorkflow },
  ].forEach((item, i) => {
    const btn = document.createElement("button");
    btn.innerHTML = `${item.label}<span class="nav-sub">${item.sub}</span>`;
    btn.dataset.panel = item.id;
    if (i === 0) btn.classList.add("active");
    btn.onclick = () => {
      nav.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      stopPolling();
      stopWfPolling();
      clearRunBannerAndAgents();
      item.mount();
    };
    nav.appendChild(btn);
  });
}

async function checkHealth() {
  const badge = document.getElementById("healthBadge");
  try {
    const h = await fetch("/actuator/health").then((r) => r.json());
    badge.textContent = h.status === "UP" ? "healthy" : h.status;
    badge.classList.toggle("up", h.status === "UP");
    badge.classList.toggle("down", h.status !== "UP");
  } catch {
    badge.textContent = "offline";
    badge.classList.add("down");
  }
}

async function loadUiHints() {
  try {
    const hints = await api("/api/app/ui-hints");
    const banner = document.getElementById("devHitlBanner");
    if (banner && hints.forceHitlPause) banner.hidden = false;
  } catch {
    /* optional endpoint */
  }
}

document.getElementById("apiKey").value = localStorage.getItem(STORAGE_KEY) || "";
document.getElementById("apiKey").addEventListener("change", (e) => {
  localStorage.setItem(STORAGE_KEY, e.target.value);
});

wireHitlButtons();
initNav();
mountGetStarted();
checkHealth();
loadUiHints();