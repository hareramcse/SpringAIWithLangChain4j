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
let lastResult = null;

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

function formatSummary(data) {
  const m = data.metadata || {};
  const e = data.evalScores;
  const lines = [];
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
    lines.push(`Uploaded file: ${wizard.uploadInfo.filename} (${wizard.uploadInfo.chunks} chunks)`);
  }
  return lines.join("\n");
}

function renderResultPanels(data) {
  lastResult = data;
  document.getElementById("summaryStats").innerHTML = buildStatsHtml(data);
  const reportText = data.report
    || (data.researchBrief && data.status !== "COMPLETED" ? data.researchBrief : null)
    || "(no report — try Research brief tab or re-run with Fresh run checked)";
  document.getElementById("resultReport").textContent = reportText;
  document.getElementById("resultBrief").textContent = data.researchBrief || data.report || "—";
  document.getElementById("resultReview").textContent = data.review || "—";
  document.getElementById("resultMeta").textContent = formatSummary(data);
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

async function pollRun(runId) {
  const status = await api(`/api/research/runs/${runId}`);
  highlightAgentPhase(status.phase);
  const banner = document.getElementById("runBanner");
  if (banner) {
    banner.hidden = false;
    document.getElementById("agentLiveLabel").textContent = status.phaseLabel || status.phase;
  }
  if (status.complete) {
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
}

function mountFlow() {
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
      wizard.uploadInfo = { filename: file.name, chunks, duplicate: !!r.duplicate };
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

function initNav() {
  const nav = document.getElementById("nav");
  const btn = document.createElement("button");
  btn.textContent = "Research flow";
  btn.classList.add("active");
  btn.onclick = () => mountFlow();
  nav.appendChild(btn);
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