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
  { key: "WRITER", label: "Writer" },
  { key: "REVIEWER", label: "Reviewer" },
  { key: "REVISER", label: "Reviser" },
  { key: "EVAL", label: "Quality score" },
];

let wizard = { step: 1, uploadOk: false, uploadInfo: null, pollTimer: null };
let wfWizard = { step: 1, workflowId: null, pollTimer: null };
let lastResult = null;
let currentPanel = "flow";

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

function setWfWizardStep(n) {
  wfWizard.step = n;
  document.querySelectorAll(".wizard-nav .wstep").forEach((el) => {
    const s = Number(el.dataset.step);
    el.classList.toggle("active", s === n);
    el.classList.toggle("done", s < n);
  });
  document.querySelectorAll("[data-wf-panel]").forEach((panel) => {
    panel.hidden = Number(panel.dataset.wfPanel) !== n;
  });
}

function setWizardStep(n) {
  wizard.step = n;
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

function highlightAgentPhase(phaseKey) {
  const order = agentPhases.map((p) => p.key);
  let idx = order.indexOf(phaseKey);
  if (phaseKey === "OUTPUT_CHECK") idx = order.indexOf("REVIEWER") + 1;
  if (phaseKey === "STARTING") idx = -1;
  document.querySelectorAll(".agent-track .agent").forEach((el, i) => {
    el.classList.remove("live", "done");
    if (idx < 0) return;
    if (i < idx) el.classList.add("done");
    if (order[i] === phaseKey) el.classList.add("live");
  });
  const liveEl = document.getElementById("agentLiveLabel");
  if (liveEl) {
    const row = agentPhases.find((p) => p.key === phaseKey);
    liveEl.textContent = row ? `Running: ${row.label}` : "Working…";
  }
}

function sourceLabel(meta) {
  if (!meta) return "—";
  if (meta.responseSource === "CACHE_HIT" || meta.cacheStatus === "hit") {
    return "Semantic cache (not a fresh pipeline run)";
  }
  return "Knowledge base (pgvector) + multi-agent pipeline";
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
  document.getElementById("summaryStats").innerHTML = buildStatsHtml(data);
  const reportText = data.report
    || (data.researchBrief && data.status !== "COMPLETED" ? data.researchBrief : null)
    || "(no report — try Research brief tab or re-run with Fresh run checked)";
  document.getElementById("resultReport").textContent = reportText;
  document.getElementById("resultBrief").textContent = data.researchBrief || data.report || "—";
  document.getElementById("resultReview").textContent = data.review || "—";
  document.getElementById("resultMeta").textContent = formatSummary(data, extraSummaryLines);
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

function stopPolling() {
  if (wizard.pollTimer) {
    clearInterval(wizard.pollTimer);
    wizard.pollTimer = null;
  }
}

function stopWfPolling() {
  if (wfWizard.pollTimer) {
    clearInterval(wfWizard.pollTimer);
    wfWizard.pollTimer = null;
  }
}

async function pollRun(runId, opts = {}) {
  const status = await api(`/api/research/runs/${runId}`);
  highlightAgentPhase(status.phase);
  const banner = document.getElementById("runBanner");
  if (banner) {
    banner.hidden = false;
    document.getElementById("agentLiveLabel").textContent = status.phaseLabel || status.phase;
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
  renderResultPanels(status.result);
  setWizardStep(3);
  document.getElementById("runBanner").hidden = true;
  if (status.result?.status === "NO_DATA") {
    toast("No grounded answer — wording may not match chunks; check Report/Brief or lower-bar uploads.");
    showContentTab("report");
  } else if (status.result?.status === "CACHED") {
    toast("Answer from semantic cache — enable Fresh run if you just uploaded new files.");
    showContentTab("report");
  } else if (status.result?.status === "BLOCKED" || status.result?.status === "MODERATED") {
    toast(status.result.error || status.result.status, true);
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

function mountFlow() {
  currentPanel = "flow";
  document.getElementById("pageTitle").textContent = "Research flow";
  stopWfPolling();
  const root = document.getElementById("panels");
  const agentTrack = agentPhases.map((a) =>
    `<div class="agent" data-agent="${a.key}">${a.label}</div>`
  ).join("");

  root.innerHTML = `
    <nav class="wizard-nav" aria-label="Steps">
      ${wizardSteps.map((s) => `
        <div class="wstep" data-step="${s.id}">
          <span class="wnum">${s.id}</span>
          <span class="wtitle">${s.title}</span>
        </div>`).join("")}
    </nav>

    <div class="card" data-wizard-panel="1">
      <h2>Step 1 — Add documents to the knowledge base</h2>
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
      <ol class="instr">
        <li>Type a clear question about the material you uploaded (at least 5 characters).</li>
        <li>The pipeline runs guardrails, then <strong>Researcher</strong> (RAG), <strong>Writer</strong>, and <strong>Reviewer</strong>.</li>
        <li>Watch the live agent indicator below while processing runs.</li>
      </ol>
      <textarea id="question" rows="3" placeholder="e.g. What is system prompt design and why does it matter?"></textarea>
      <label style="display:flex;gap:0.4rem;align-items:center;margin:0.75rem 0;font-size:0.85rem;color:var(--muted)">
        <input type="checkbox" id="skipCache" checked /> Fresh run (skip semantic cache — recommended after upload)
      </label>
      <div class="agent-track" id="agentTrack">${agentTrack}</div>
      <p class="agent-live" id="runBanner" hidden><span class="pulse"></span> <span id="agentLiveLabel">Running…</span></p>
      <button class="btn" id="runResearchBtn">Run research</button>
      <button class="btn secondary" id="wizardBack1" style="margin-left:0.5rem">← Back</button>
    </div>

    <div class="card" data-wizard-panel="3" hidden>
      <h2>Step 3 — Results</h2>
      <p class="hint">Source, tokens, eval scores, and full agent outputs from the completed run.</p>
      <div class="stats" id="summaryStats"></div>
      <div class="result-tabs">
        <button type="button" class="tab-btn active" data-tab="report">Report</button>
        <button type="button" class="tab-btn" data-tab="brief">Research brief</button>
        <button type="button" class="tab-btn" data-tab="review">Review</button>
        <button type="button" class="tab-btn" data-tab="info">Run summary</button>
      </div>
      <pre class="out" id="resultReport" data-result-pane="report"></pre>
      <pre class="out" id="resultBrief" data-result-pane="brief" hidden></pre>
      <pre class="out" id="resultReview" data-result-pane="review" hidden></pre>
      <pre class="out" id="resultMeta" data-result-pane="info" hidden></pre>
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
    setWizardStep(2);
    document.getElementById("question").value = "";
    stopPolling();
  };

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.onclick = () => showContentTab(btn.dataset.tab);
  });

  document.getElementById("runResearchBtn").onclick = async () => {
    const question = document.getElementById("question").value.trim();
    if (question.length < 5) return toast("Enter a question with at least 5 characters", true);
    if (!wizard.uploadOk) return toast("Complete step 1 (upload) first", true);

    stopPolling();
    const btn = document.getElementById("runResearchBtn");
    btn.disabled = true;
    highlightAgentPhase("STARTING");
    document.getElementById("runBanner").hidden = false;
    document.getElementById("agentLiveLabel").textContent = "Starting pipeline…";

    try {
      const { runId } = await api("/api/research/runs", {
        method: "POST",
        body: JSON.stringify({ question, skipCache: document.getElementById("skipCache").checked }),
      });
      await pollRun(runId);
      wizard.pollTimer = setInterval(() => pollRun(runId).catch((e) => {
        stopPolling();
        btn.disabled = false;
        toast(e.message, true);
      }), 600);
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
  stopPolling();
  stopWfPolling();

  const agentTrack = agentPhases.map((a) =>
    `<div class="agent" data-agent="${a.key}">${a.label}</div>`
  ).join("");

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
      <ol class="instr">
        <li>Enter your research question (same as Research flow).</li>
        <li>Click <strong>Start workflow</strong> — you get a workflow ID and live agent progress.</li>
        <li>To re-run an existing workflow, enter its ID and click <strong>Resume workflow</strong>.</li>
      </ol>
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
      <div class="agent-track">${agentTrack}</div>
      <p class="agent-live" id="runBanner" hidden><span class="pulse"></span> <span id="agentLiveLabel">Running…</span></p>
      <button class="btn" id="wfStartBtn">Start workflow</button>
      <button class="btn secondary" id="wfBack1" style="margin-left:0.5rem">← Back</button>
    </div>

    <div class="card" data-wf-panel="3" hidden>
      <h2>Step 3 — Results &amp; database audit</h2>
      <p class="hint">Pipeline output plus Postgres audit entries for workflow <strong id="wfIdLabel">—</strong>.</p>
      <div class="stats" id="summaryStats"></div>
      <div class="result-tabs">
        <button type="button" class="tab-btn active" data-tab="report">Report</button>
        <button type="button" class="tab-btn" data-tab="brief">Research brief</button>
        <button type="button" class="tab-btn" data-tab="review">Review</button>
        <button type="button" class="tab-btn" data-tab="info">Run summary</button>
        <button type="button" class="tab-btn" data-tab="audit">DB audit</button>
      </div>
      <pre class="out" id="resultReport" data-result-pane="report"></pre>
      <pre class="out" id="resultBrief" data-result-pane="brief" hidden></pre>
      <pre class="out" id="resultReview" data-result-pane="review" hidden></pre>
      <pre class="out" id="resultMeta" data-result-pane="info" hidden></pre>
      <pre class="out" id="wfAuditOut" data-result-pane="audit" hidden>—</pre>
      <button class="btn secondary" id="wfNewRun" style="margin-top:1rem">New workflow run</button>
    </div>
  `;

  bindWorkflow();
  setWfWizardStep(1);
}

function bindWorkflow() {
  document.getElementById("wfToStep2").onclick = () => setWfWizardStep(2);
  document.getElementById("wfBack1").onclick = () => setWfWizardStep(1);
  document.getElementById("wfNewRun").onclick = () => {
    setWfWizardStep(2);
    document.getElementById("wfQuestion").value = "";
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
    document.getElementById("wfWorkflowId").value = workflowId;
    const onDone = async (status) => {
      stopWfPolling();
      document.getElementById("wfStartBtn").disabled = false;
      document.getElementById("wfResumeBtn").disabled = false;
      document.getElementById("runBanner").hidden = true;
      if (status.error) {
        toast(status.error, true);
        return;
      }
      document.getElementById("wfIdLabel").textContent = workflowId;
      renderResultPanels(status.result, [
        `Durable workflow ID: ${workflowId} (Postgres audit available)`,
        `DB state: see Audit tab`,
      ]);
      setWfWizardStep(3);
      await loadWorkflowAudit(workflowId);
      showContentTab("report");
      toast("Workflow complete");
    };

    await pollRun(runId, { stopPolling: stopWfPolling, onComplete: onDone });
    wfWizard.pollTimer = setInterval(() => pollRun(runId, {
      stopPolling: stopWfPolling,
      onComplete: onDone,
    }).catch((e) => {
      stopWfPolling();
      document.getElementById("wfStartBtn").disabled = false;
      document.getElementById("wfResumeBtn").disabled = false;
      toast(e.message, true);
    }), 600);
  }

  document.getElementById("wfStartBtn").onclick = async () => {
    const question = document.getElementById("wfQuestion").value.trim();
    if (question.length < 5) return toast("Enter a question with at least 5 characters", true);
    stopWfPolling();
    document.getElementById("wfStartBtn").disabled = true;
    document.getElementById("wfResumeBtn").disabled = true;
    document.getElementById("runBanner").hidden = false;
    highlightAgentPhase("STARTING");
    try {
      const { workflowId, runId } = await api("/api/workflow/runs", {
        method: "POST",
        body: JSON.stringify({
          question,
          skipCache: document.getElementById("wfSkipCache").checked,
        }),
      });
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
      if (state === "COMPLETED") {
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
    document.getElementById("wfStartBtn").disabled = true;
    document.getElementById("wfResumeBtn").disabled = true;
    try {
      const { workflowId, runId } = await api(`/api/workflow/${id}/resume-run`, { method: "POST" });
      document.getElementById("wfQuestion").value = (await api(`/api/workflow/${workflowId}`)).workflow?.question || "";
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
    { id: "flow", label: "Research flow", mount: mountFlow },
    { id: "workflow", label: "Workflow", mount: mountWorkflow },
  ].forEach((item, i) => {
    const btn = document.createElement("button");
    btn.textContent = item.label;
    btn.dataset.panel = item.id;
    if (i === 0) btn.classList.add("active");
    btn.onclick = () => {
      nav.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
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

document.getElementById("apiKey").value = localStorage.getItem(STORAGE_KEY) || "";
document.getElementById("apiKey").addEventListener("change", (e) => {
  localStorage.setItem(STORAGE_KEY, e.target.value);
});

initNav();
mountFlow();
checkHealth();