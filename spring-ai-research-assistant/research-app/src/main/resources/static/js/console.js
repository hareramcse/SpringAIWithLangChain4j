const STORAGE_KEY = "ra-api-key";

const sections = [
  { id: "flow", label: "Research flow", title: "Research flow" },
  { id: "approvals", label: "Approvals", title: "Human review" },
  { id: "tools", label: "More tools", title: "More tools" },
];

const pipelineSteps = [
  { key: "guardrails", label: "Guardrails" },
  { key: "researcher", label: "Researcher" },
  { key: "writer", label: "Writer" },
  { key: "reviewer", label: "Reviewer" },
  { key: "done", label: "Done" },
];

let resultCache = { report: "", brief: "", review: "", meta: "", lastStatus: null };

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
    const hint = res.status === 401 ? " — set Admin API key in Settings" : "";
    throw new Error(`${res.status}: ${msg}${hint}`);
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
  setTimeout(() => el.classList.remove("show"), 4000);
}

function setPipelineStep(index) {
  document.querySelectorAll(".flow-track .step").forEach((el, i) => {
    el.classList.remove("live", "done");
    if (i < index) el.classList.add("done");
    if (i === index) el.classList.add("live");
  });
}

function setStatusPill(status) {
  const el = document.getElementById("resultStatus");
  if (!el) return;
  const label = status || "Ready";
  el.textContent = label;
  el.className = "status-pill";
  if (!status || status === "Ready") el.classList.add("idle");
  else if (status === "Running…") el.classList.add("live");
  else if (status === "COMPLETED" || status === "CACHED") el.classList.add("ok");
  else if (status === "AWAITING_APPROVAL" || status === "PARTIAL") el.classList.add("warn");
  else if (status === "NO_DATA") el.classList.add("warn");
  else if (status === "BLOCKED" || status === "MODERATED" || status === "FAILED" || status === "Error") {
    el.classList.add("err");
  }
}

function restoreFlowResults() {
  if (resultCache.lastStatus) {
    setStatusPill(resultCache.lastStatus);
    setPipelineStep(4);
    showResultTab("report");
  } else {
    setStatusPill("Ready");
    setPipelineStep(-1);
    const out = document.getElementById("resultOut");
    if (out && !resultCache.report) {
      out.textContent = "Run step 2 to see output here.";
    } else if (out) {
      showResultTab("report");
    }
  }
}

function showResultTab(tab) {
  document.querySelectorAll(".tab-btn").forEach((b) => {
    b.classList.toggle("active", b.dataset.tab === tab);
  });
  const out = document.getElementById("resultOut");
  if (!out) return;
  const map = {
    report: resultCache.report,
    brief: resultCache.brief,
    review: resultCache.review,
    info: resultCache.meta,
  };
  out.textContent = map[tab] || "—";
}

function applyResearchResult(data) {
  resultCache.report = data.report || "(no report yet)";
  resultCache.brief = data.researchBrief || "—";
  resultCache.review = data.review || "—";
  resultCache.meta = JSON.stringify({
    status: data.status,
    metadata: data.metadata,
    approvalPipelineId: data.approvalPipelineId,
    error: data.error,
  }, null, 2);
  resultCache.lastStatus = data.status;
  setStatusPill(data.status);
  setPipelineStep(4);
  showResultTab("report");
  if (data.status === "AWAITING_APPROVAL") {
    toast("Reviewer sent this to human approval — open Approvals in the sidebar.");
  }
  if (data.status === "NO_DATA") {
    toast("No matching knowledge in the index — check Research brief or ingest documents.");
    showResultTab("brief");
  }
  if (data.status === "BLOCKED" || data.status === "MODERATED") {
    toast(data.error || data.status, true);
    showResultTab("info");
  }
}

function flowPanel() {
  const track = pipelineSteps.map((s, i) => `
    <div class="step" data-idx="${i}">
      <span class="num">${i + 1}</span>${s.label}
    </div>`).join("");

  return `
    <div class="card">
      <h2>End-to-end path</h2>
      <p class="hint">Your question hits the vector knowledge base, then LangGraph runs three agents. Optional: add documents first so RAG has context.</p>
      <div class="flow-map" aria-hidden="true">
        <span class="node">Knowledge (RAG)</span><span class="arrow">→</span>
        <span class="node">Guardrails</span><span class="arrow">→</span>
        <span class="node">Researcher</span><span class="arrow">→</span>
        <span class="node">Writer</span><span class="arrow">→</span>
        <span class="node">Reviewer</span><span class="arrow">→</span>
        <span class="node">Report</span>
      </div>
      <div class="flow-track" id="pipeline">${track}</div>
    </div>

    <details class="fold">
      <summary>Step 1 · Add knowledge (optional)</summary>
      <p class="hint">Upload or paste content into pgvector before asking, unless you attach a file in step 2.</p>
      <label class="field-label" for="kbFile">File</label>
      <input type="file" id="kbFile" />
      <button class="btn secondary" id="kbUploadBtn" style="margin:0.5rem 0 0.75rem">Upload to knowledge base</button>
      <label class="field-label" for="kbText">Or paste text</label>
      <textarea id="kbText" placeholder="At least 10 characters…" rows="4"></textarea>
      <button class="btn secondary" id="kbTextBtn" style="margin-top:0.5rem">Add text</button>
    </details>

    <div class="card step-card">
      <div class="step-tag">Step 2</div>
      <h2>Ask your question</h2>
      <textarea id="question" rows="3" placeholder="e.g. What are the trade-offs of pgvector vs dedicated vector DBs?"></textarea>
      <details class="fold" style="margin-top:0.75rem;border:none;padding:0">
        <summary>Attach a document with this question</summary>
        <input type="file" id="researchFile" style="margin-top:0.5rem" />
        <p class="hint">Ingests the file, then runs the same pipeline (default question if left blank above).</p>
      </details>
      <label style="display:flex;gap:0.4rem;align-items:center;margin:0.75rem 0;font-size:0.85rem;color:var(--muted)">
        <input type="checkbox" id="skipCache" /> Fresh run (skip semantic cache)
      </label>
      <button class="btn" id="runResearch">Run research pipeline</button>
    </div>

    <div class="card step-card">
      <div class="step-tag">Step 3</div>
      <h2>Results</h2>
      <span class="status-pill idle" id="resultStatus">Ready</span>
      <div class="result-tabs">
        <button type="button" class="tab-btn active" data-tab="report">Report</button>
        <button type="button" class="tab-btn" data-tab="brief">Research brief</button>
        <button type="button" class="tab-btn" data-tab="review">Review</button>
        <button type="button" class="tab-btn" data-tab="info">Details</button>
      </div>
      <pre class="out" id="resultOut">Run step 2 to see output here.</pre>
    </div>

    <details class="fold">
      <summary>Step 4 · Follow-up chat (optional)</summary>
      <p class="hint">Same session id keeps conversation memory after a research run.</p>
      <div class="grid-2" style="margin-top:0.5rem">
        <div>
          <label class="field-label" for="sessionId">Session id</label>
          <input type="text" id="sessionId" placeholder="demo-session" />
        </div>
        <div>
          <label class="field-label" for="followUp">Message</label>
          <input type="text" id="followUp" placeholder="Ask about the report…" />
        </div>
      </div>
      <button class="btn secondary" id="runConversation" style="margin-top:0.5rem">Send follow-up</button>
      <pre class="out" id="outConversation" style="margin-top:0.5rem">—</pre>
    </details>
  `;
}

function approvalsPanel() {
  return `
    <div class="card">
      <h2>Pending human review</h2>
      <p class="hint">When the Reviewer score is low, the pipeline pauses here until you approve or reject.</p>
      <button class="btn secondary" id="refreshApprovals">Refresh list</button>
      <div id="approvalList" style="margin-top:0.75rem"></div>
    </div>
  `;
}

function toolsPanel() {
  return `
    <p class="hint" style="margin:0 0 1rem">Power-user APIs — same backend as Swagger. Admin routes need an API key when configured.</p>

    <details class="fold">
      <summary>Workflow (database audit trail)</summary>
      <textarea id="wfQuestion" placeholder="Research question" rows="2"></textarea>
      <button class="btn" id="wfStart" style="margin-top:0.5rem">Start workflow</button>
      <div style="display:flex;gap:0.5rem;margin-top:0.75rem;flex-wrap:wrap">
        <input type="number" id="wfId" placeholder="Workflow id" style="max-width:140px" />
        <button class="btn secondary" id="wfStatus">Status</button>
        <button class="btn secondary" id="wfResume">Resume</button>
        <button class="btn secondary" id="wfAudit">Audit</button>
      </div>
      <pre class="out" id="wfOut" style="margin-top:0.75rem">—</pre>
    </details>

    <details class="fold">
      <summary>Evaluation</summary>
      <textarea id="evalQ" placeholder="Question to score" rows="2"></textarea>
      <textarea id="evalA" placeholder="Optional answer" rows="2" style="margin-top:0.5rem"></textarea>
      <button class="btn" id="evalRun" style="margin-top:0.5rem">Run single eval</button>
      <pre class="out" id="evalOut" style="margin-top:0.75rem">—</pre>
    </details>

    <details class="fold">
      <summary>Operations & index</summary>
      <button class="btn secondary" id="loadOps">Load costs & cache</button>
      <button class="btn secondary" id="healthBtn">Index health</button>
      <div class="stats" id="opsStats" style="margin-top:0.75rem"></div>
      <pre class="out" id="opsTraces" style="margin-top:0.75rem">—</pre>
    </details>
  `;
}

const panelHtml = { flow: flowPanel, approvals: approvalsPanel, tools: toolsPanel };

function mountPanel(id) {
  const root = document.getElementById("panels");
  root.innerHTML = `<section class="panel active">${panelHtml[id]()}</section>`;
  if (id === "flow") bindFlow();
  if (id === "approvals") bindApprovals();
  if (id === "tools") bindTools();
}

function bindFlow() {
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.onclick = () => showResultTab(btn.dataset.tab);
  });

  document.getElementById("kbUploadBtn").onclick = async () => {
    const file = document.getElementById("kbFile").files[0];
    if (!file) return toast("Choose a file first", true);
    const fd = new FormData();
    fd.append("file", file);
    fd.append("category", "general");
    try {
      const r = await api("/api/documents/upload", { method: "POST", body: fd });
      toast(`Added ${r.chunksCreated} chunks to the knowledge base`);
    } catch (e) { toast(e.message, true); }
  };

  document.getElementById("kbTextBtn").onclick = async () => {
    try {
      const r = await api("/api/documents/ingest-text", {
        method: "POST",
        body: JSON.stringify({
          text: document.getElementById("kbText").value,
          source: "console",
          category: "general",
        }),
      });
      toast(`Added ${r.chunksCreated} chunks`);
    } catch (e) { toast(e.message, true); }
  };

  document.getElementById("runResearch").onclick = async () => {
    const question = document.getElementById("question").value.trim();
    const file = document.getElementById("researchFile")?.files[0];
    if (!file && question.length < 5) return toast("Enter a question (5+ chars) or attach a file", true);

    setPipelineStep(0);
    setStatusPill("Running…");
    try {
      setPipelineStep(1);
      let data;
      if (file) {
        const fd = new FormData();
        fd.append("file", file);
        if (question.length >= 5) fd.append("question", question);
        fd.append("category", "upload");
        fd.append("skipCache", String(document.getElementById("skipCache").checked));
        data = await api("/api/research/with-document", { method: "POST", body: fd });
      } else {
        data = await api("/api/research", {
          method: "POST",
          body: JSON.stringify({ question, skipCache: document.getElementById("skipCache").checked }),
        });
      }
      setPipelineStep(4);
      applyResearchResult(data);
    } catch (e) {
      toast(e.message, true);
      setPipelineStep(0);
      resultCache.lastStatus = "Error";
      setStatusPill("Error");
    }
  };

  restoreFlowResults();

  document.getElementById("runConversation").onclick = async () => {
    const sessionId = document.getElementById("sessionId").value.trim();
    const message = document.getElementById("followUp").value.trim();
    if (!sessionId || !message) return toast("Session id and message required", true);
    try {
      const r = await api("/api/conversation", {
        method: "POST",
        body: JSON.stringify({ sessionId, message }),
      });
      document.getElementById("outConversation").textContent = r.response || "—";
    } catch (e) { toast(e.message, true); }
  };
}

async function renderApprovals() {
  const list = document.getElementById("approvalList");
  try {
    const data = await api("/api/approvals");
    const entries = Object.values(data || {}).filter((a) => a.status === "PENDING");
    if (!entries.length) {
      list.innerHTML = "<p class=\"muted\">Nothing waiting — run research until Reviewer requests HITL.</p>";
      return;
    }
    list.innerHTML = entries.map((a) => `
      <div class="card" style="margin-bottom:0.5rem">
        <strong>${a.pipelineId}</strong> · score ${a.reviewScore}<br/>
        <small class="muted">${a.reason}</small>
        <textarea class="feedback-${a.pipelineId}" placeholder="Optional feedback" rows="2" style="margin-top:0.35rem"></textarea>
        <div style="display:flex;gap:0.5rem;margin-top:0.35rem">
          <button class="btn" data-approve="${a.pipelineId}" data-ok="true">Approve</button>
          <button class="btn secondary" data-approve="${a.pipelineId}" data-ok="false">Reject</button>
        </div>
      </div>`).join("");
    list.querySelectorAll("[data-approve]").forEach((btn) => {
      btn.onclick = async () => {
        const id = btn.dataset.approve;
        const fb = document.querySelector(`.feedback-${id}`).value;
        try {
          await api(`/api/approvals/${id}/decide`, {
            method: "POST",
            body: JSON.stringify({ approved: btn.dataset.ok === "true", feedback: fb }),
          });
          toast("Decision saved");
          renderApprovals();
        } catch (e) { toast(e.message, true); }
      };
    });
  } catch (e) { list.innerHTML = `<p class="muted">${e.message}</p>`; }
}

function bindApprovals() {
  document.getElementById("refreshApprovals").onclick = renderApprovals;
  renderApprovals();
}

function bindTools() {
  document.getElementById("wfStart").onclick = async () => {
    try {
      const r = await api("/api/workflow/start", {
        method: "POST",
        body: JSON.stringify({ question: document.getElementById("wfQuestion").value }),
      });
      document.getElementById("wfOut").textContent = JSON.stringify(r, null, 2);
      if (r.workflowId) document.getElementById("wfId").value = r.workflowId;
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("wfStatus").onclick = async () => {
    const id = document.getElementById("wfId").value;
    try {
      document.getElementById("wfOut").textContent = JSON.stringify(await api(`/api/workflow/${id}/status`), null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("wfResume").onclick = async () => {
    const id = document.getElementById("wfId").value;
    try {
      document.getElementById("wfOut").textContent = JSON.stringify(await api(`/api/workflow/${id}/resume`, { method: "POST" }), null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("wfAudit").onclick = async () => {
    const id = document.getElementById("wfId").value;
    try {
      document.getElementById("wfOut").textContent = JSON.stringify(await api(`/api/workflow/${id}/audit`), null, 2);
    } catch (e) { toast(e.message, true); }
  };

  document.getElementById("evalRun").onclick = async () => {
    const answer = document.getElementById("evalA").value.trim();
    try {
      const body = { question: document.getElementById("evalQ").value.trim() };
      if (answer) body.answer = answer;
      const r = await api("/api/eval/run", { method: "POST", body: JSON.stringify(body) });
      document.getElementById("evalOut").textContent = JSON.stringify(r, null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("loadOps").onclick = async () => {
    try {
      const [costs, cache, traces] = await Promise.all([
        api("/api/admin/costs"),
        api("/api/admin/cache/stats"),
        api("/api/admin/traces?limit=10"),
      ]);
      const totalCost = costs.totalCost ?? 0;
      const llmCalls = costs.totalCalls ?? 0;
      const hits = cache.hits ?? 0;
      const misses = cache.misses ?? 0;
      const cacheNote = cache.enabled === false ? " (disabled)" : "";
      document.getElementById("opsStats").innerHTML = `
        <div class="stat"><div class="val">$${totalCost < 0.0001 && llmCalls > 0 ? totalCost.toFixed(6) : totalCost.toFixed(4)}</div><div class="lbl">Total cost · ${llmCalls} LLM calls</div></div>
        <div class="stat"><div class="val">${hits}</div><div class="lbl">Cache hits${cacheNote}</div></div>
        <div class="stat"><div class="val">${misses}</div><div class="lbl">Cache misses${cacheNote}</div></div>`;
      if (llmCalls === 0) {
        toast("No LLM costs recorded yet — run Research flow or Eval first, then refresh.");
      }
      document.getElementById("opsTraces").textContent = JSON.stringify(traces, null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("healthBtn").onclick = async () => {
    try {
      document.getElementById("opsTraces").textContent = JSON.stringify(await api("/api/data/index-health"), null, 2);
    } catch (e) { toast(e.message, true); }
  };
}

function initNav() {
  const nav = document.getElementById("nav");
  sections.forEach((s, i) => {
    const btn = document.createElement("button");
    btn.textContent = s.label;
    btn.dataset.id = s.id;
    if (i === 0) btn.classList.add("active");
    btn.onclick = () => {
      nav.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      document.getElementById("pageTitle").textContent = s.title;
      mountPanel(s.id);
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
mountPanel("flow");
checkHealth();