const STORAGE_KEY = "ra-api-key";

const sections = [
  { id: "research", label: "Research" },
  { id: "knowledge", label: "Knowledge" },
  { id: "workflow", label: "Workflow" },
  { id: "approvals", label: "Approvals" },
  { id: "eval", label: "Evaluation" },
  { id: "ops", label: "Operations" },
];

const pipelineSteps = ["Guardrails", "Researcher", "Writer", "Reviewer", "Done"];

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
    const hint = res.status === 401 ? " (set X-API-Key in the sidebar for admin routes)" : "";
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
  document.querySelectorAll(".pipeline .step").forEach((el, i) => {
    el.classList.remove("live", "done");
    if (i < index) el.classList.add("done");
    if (i === index) el.classList.add("live");
  });
}

function researchPanel() {
  return `
    <div class="card">
      <h2>Multi-agent research</h2>
      <div class="pipeline" id="pipeline">
        ${pipelineSteps.map((s) => `<span class="step">${s}</span>`).join('<span>→</span>')}
      </div>
      <label class="field-label" for="question">Question</label>
      <textarea id="question" placeholder="What should we research? (optional when uploading a file)"></textarea>
      <label class="field-label" for="researchFile" style="margin-top:0.75rem">Optional document (PDF, DOCX, TXT, …)</label>
      <input type="file" id="researchFile" />
      <label class="field-label" for="uploadCategory" style="margin-top:0.5rem">Upload category</label>
      <input type="text" id="uploadCategory" value="upload" />
      <div style="margin-top:0.75rem;display:flex;gap:0.5rem;align-items:center;flex-wrap:wrap">
        <label><input type="checkbox" id="skipCache" /> Skip semantic cache</label>
        <button class="btn" id="runResearch">Run pipeline</button>
        <button class="btn secondary" id="runStream">Stream (SSE)</button>
      </div>
      <p class="hint" style="margin-top:0.5rem;font-size:0.85rem;opacity:0.85">With a file selected, the API ingests it then runs research (default question if empty).</p>
    </div>
    <div class="grid-2">
      <div class="card"><h2>Report</h2><pre class="out" id="outReport">—</pre></div>
      <div class="card"><h2>Metadata</h2><pre class="out" id="outMeta">—</pre></div>
    </div>
    <div class="card"><h2>Research brief & review</h2><pre class="out" id="outExtra">—</pre></div>
    <div class="card">
      <h2>Follow-up conversation</h2>
      <p class="hint" style="font-size:0.85rem;opacity:0.85;margin:0 0 0.5rem">Uses chat memory per session after you have run research (same session id keeps context).</p>
      <label class="field-label" for="sessionId">Session ID</label>
      <input type="text" id="sessionId" placeholder="e.g. my-session-1" />
      <label class="field-label" for="followUp" style="margin-top:0.5rem">Message</label>
      <textarea id="followUp" placeholder="Ask a follow-up about the report"></textarea>
      <button class="btn secondary" id="runConversation" style="margin-top:0.5rem">Send</button>
      <pre class="out" id="outConversation" style="margin-top:0.75rem">—</pre>
    </div>
  `;
}

function knowledgePanel() {
  return `
    <div class="grid-2">
      <div class="card">
        <h2>Upload document</h2>
        <input type="file" id="file" />
        <label class="field-label" for="category">Category</label>
        <input type="text" id="category" value="general" />
        <button class="btn" id="uploadBtn" style="margin-top:0.75rem">Ingest file</button>
      </div>
      <div class="card">
        <h2>Ingest text (data pipeline)</h2>
        <p class="hint" style="font-size:0.85rem;opacity:0.85;margin:0 0 0.5rem"><code>POST /api/data/ingest</code> — cleaning, dedupe, versioning.</p>
        <input type="text" id="src" placeholder="Source name (required)" />
        <label class="field-label" for="ingestCategory">Category</label>
        <input type="text" id="ingestCategory" value="general" />
        <textarea id="ingestText" placeholder="Paste text (min 10 chars)"></textarea>
        <button class="btn" id="ingestBtn" style="margin-top:0.5rem">Ingest</button>
        <button class="btn secondary" id="ingestTextSimple" style="margin-top:0.5rem;margin-left:0.35rem">Quick ingest (documents API)</button>
      </div>
    </div>
    <div class="card">
      <h2>Index health & versions</h2>
      <div style="display:flex;gap:0.5rem;flex-wrap:wrap">
        <button class="btn secondary" id="healthBtn">Index health</button>
        <button class="btn secondary" id="versionsBtn">Document versions</button>
        <button class="btn secondary" id="pipelineStatsBtn">Pipeline stats</button>
      </div>
      <pre class="out" id="indexHealth" style="margin-top:0.75rem">—</pre>
    </div>
  `;
}

function workflowPanel() {
  return `
    <div class="card">
      <h2>Durable workflow</h2>
      <textarea id="wfQuestion" placeholder="Research question"></textarea>
      <button class="btn" id="wfStart" style="margin-top:0.5rem">Start workflow</button>
    </div>
    <div class="card">
      <h2>Lookup / resume</h2>
      <input type="number" id="wfId" placeholder="Workflow ID" />
      <div style="display:flex;gap:0.5rem;margin-top:0.5rem">
        <button class="btn secondary" id="wfStatus">Status</button>
        <button class="btn secondary" id="wfResume">Resume</button>
        <button class="btn secondary" id="wfAudit">Audit trail</button>
      </div>
      <pre class="out" id="wfOut" style="margin-top:0.75rem">—</pre>
    </div>
  `;
}

function approvalsPanel() {
  return `
    <div class="card">
      <h2>Human-in-the-loop queue</h2>
      <button class="btn secondary" id="refreshApprovals">Refresh</button>
      <div id="approvalList" style="margin-top:0.75rem"></div>
    </div>
  `;
}

function evalPanel() {
  return `
    <div class="grid-2">
      <div class="card">
        <h2>Single eval</h2>
        <textarea id="evalQ" placeholder="Question"></textarea>
        <textarea id="evalA" placeholder="Optional answer to score"></textarea>
        <button class="btn" id="evalRun" style="margin-top:0.5rem">Evaluate</button>
        <pre class="out" id="evalOut" style="margin-top:0.75rem">—</pre>
      </div>
      <div class="card">
        <h2>Regression suite</h2>
        <button class="btn" id="regressionRun">Run regression</button>
        <button class="btn secondary" id="regressionLast">Last report</button>
        <pre class="out" id="regOut" style="margin-top:0.75rem">—</pre>
      </div>
    </div>
  `;
}

function opsPanel() {
  return `
    <div class="card">
      <h2>Observability</h2>
      <p class="hint" style="font-size:0.85rem;opacity:0.85;margin:0 0 0.5rem"><code>/api/admin/*</code> — requires sidebar API key when <code>API_KEY</code> is set.</p>
      <button class="btn secondary" id="loadOps">Refresh</button>
      <div class="stats" id="opsStats" style="margin-top:0.75rem"></div>
      <pre class="out" id="opsTraces" style="margin-top:0.75rem">—</pre>
    </div>
  `;
}

const panelHtml = {
  research: researchPanel,
  knowledge: knowledgePanel,
  workflow: workflowPanel,
  approvals: approvalsPanel,
  eval: evalPanel,
  ops: opsPanel,
};

function mountPanel(id) {
  const root = document.getElementById("panels");
  root.innerHTML = `<section class="panel active" id="panel-${id}">${panelHtml[id]()}</section>`;
  if (id === "research") bindResearch();
  if (id === "knowledge") bindKnowledge();
  if (id === "workflow") bindWorkflow();
  if (id === "approvals") bindApprovals();
  if (id === "eval") bindEval();
  if (id === "ops") bindOps();
}

function bindResearch() {
  document.getElementById("runResearch").onclick = async () => {
    const question = document.getElementById("question").value.trim();
    const file = document.getElementById("researchFile").files[0];
    if (!file && question.length < 5) return toast("Enter a question (5+ chars) or choose a file", true);
    setPipelineStep(0);
    try {
      setPipelineStep(file ? 1 : 2);
      let data;
      if (file) {
        const fd = new FormData();
        fd.append("file", file);
        if (question.length >= 5) fd.append("question", question);
        fd.append("category", document.getElementById("uploadCategory").value || "upload");
        fd.append("skipCache", String(document.getElementById("skipCache").checked));
        data = await api("/api/research/with-document", { method: "POST", body: fd });
      } else {
        data = await api("/api/research", {
          method: "POST",
          body: JSON.stringify({ question, skipCache: document.getElementById("skipCache").checked }),
        });
      }
      setPipelineStep(4);
      document.getElementById("outReport").textContent = data.report || "(no report)";
      document.getElementById("outMeta").textContent = JSON.stringify(
        {
          status: data.status,
          metadata: data.metadata,
          approvalPipelineId: data.approvalPipelineId,
          error: data.error,
        },
        null, 2);
      if (data.status === "BLOCKED" || data.status === "MODERATED") {
        toast(data.error || data.status, true);
      }
      document.getElementById("outExtra").textContent = JSON.stringify(
        { researchBrief: data.researchBrief, review: data.review, error: data.error }, null, 2);
    } catch (e) {
      toast(e.message, true);
      setPipelineStep(0);
    }
  };

  document.getElementById("runStream").onclick = () => {
    const question = document.getElementById("question").value.trim();
    if (question.length < 5) return toast("Question must be at least 5 characters", true);
    setPipelineStep(0);
    const es = new EventSource(`/api/research/stream?question=${encodeURIComponent(question)}`);
    es.addEventListener("status", (e) => {
      if (e.data.includes("Guardrails")) setPipelineStep(0);
      if (e.data.includes("knowledge")) setPipelineStep(1);
      if (e.data.includes("report")) setPipelineStep(2);
    });
    es.addEventListener("research", (e) => {
      document.getElementById("outExtra").textContent = e.data;
      setPipelineStep(1);
    });
    es.addEventListener("report", (e) => {
      document.getElementById("outReport").textContent = e.data;
      setPipelineStep(2);
    });
    es.addEventListener("review", (e) => {
      setPipelineStep(3);
      const prev = document.getElementById("outExtra").textContent;
      document.getElementById("outExtra").textContent = prev + "\n\n--- review ---\n" + e.data;
    });
    es.addEventListener("done", (e) => {
      setPipelineStep(4);
      document.getElementById("outMeta").textContent = `status: ${e.data}`;
      es.close();
    });
    es.addEventListener("error", (e) => {
      if (e.data) {
        toast(String(e.data), true);
        es.close();
        return;
      }
      if (es.readyState === EventSource.CLOSED) return;
      toast("Stream error", true);
      es.close();
    });
  };

  document.getElementById("runConversation").onclick = async () => {
    const sessionId = document.getElementById("sessionId").value.trim();
    const message = document.getElementById("followUp").value.trim();
    if (!sessionId || !message) return toast("Session ID and message are required", true);
    try {
      const r = await api("/api/conversation", {
        method: "POST",
        body: JSON.stringify({ sessionId, message }),
      });
      document.getElementById("outConversation").textContent = r.response || JSON.stringify(r, null, 2);
    } catch (e) { toast(e.message, true); }
  };
}

function bindKnowledge() {
  document.getElementById("uploadBtn").onclick = async () => {
    const file = document.getElementById("file").files[0];
    if (!file) return toast("Choose a file", true);
    const fd = new FormData();
    fd.append("file", file);
    fd.append("category", document.getElementById("category").value || "general");
    try {
      const r = await api("/api/documents/upload", { method: "POST", body: fd });
      toast(`Ingested ${r.chunksCreated} chunks`);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("ingestBtn").onclick = async () => {
    try {
      const r = await api("/api/data/ingest", {
        method: "POST",
        body: JSON.stringify({
          text: document.getElementById("ingestText").value,
          source: document.getElementById("src").value || "ui-upload",
          category: document.getElementById("ingestCategory").value || "general",
        }),
      });
      toast(r.message ? `${r.status}: ${r.message}` : `Ingested ${r.chunks ?? 0} chunks`);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("ingestTextSimple").onclick = async () => {
    try {
      const r = await api("/api/documents/ingest-text", {
        method: "POST",
        body: JSON.stringify({
          text: document.getElementById("ingestText").value,
          source: document.getElementById("src").value || "ui-upload",
          category: document.getElementById("ingestCategory").value || "general",
        }),
      });
      toast(`Quick ingest: ${r.chunksCreated} chunks`);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("healthBtn").onclick = async () => {
    try {
      document.getElementById("indexHealth").textContent = JSON.stringify(await api("/api/data/index-health"), null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("versionsBtn").onclick = async () => {
    try {
      document.getElementById("indexHealth").textContent = JSON.stringify(await api("/api/data/versions"), null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("pipelineStatsBtn").onclick = async () => {
    try {
      document.getElementById("indexHealth").textContent = JSON.stringify(await api("/api/data/pipeline-stats"), null, 2);
    } catch (e) { toast(e.message, true); }
  };
}

function bindWorkflow() {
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
}

async function renderApprovals() {
  const list = document.getElementById("approvalList");
  try {
    const data = await api("/api/approvals");
    const entries = Object.values(data || {}).filter((a) => a.status === "PENDING");
    if (!entries.length) {
      list.innerHTML = "<p class=\"muted\">No pending approvals.</p>";
      return;
    }
    list.innerHTML = entries.map((a) => `
      <div class="card" style="margin-bottom:0.5rem">
        <strong>${a.pipelineId}</strong> · score ${a.reviewScore}<br/>
        <small>${a.reason}</small>
        <textarea class="feedback-${a.pipelineId}" placeholder="Feedback"></textarea>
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
          toast("Decision recorded");
          renderApprovals();
        } catch (e) { toast(e.message, true); }
      };
    });
  } catch (e) { list.innerHTML = `<p>${e.message}</p>`; }
}

function bindApprovals() {
  document.getElementById("refreshApprovals").onclick = renderApprovals;
  renderApprovals();
}

function bindEval() {
  document.getElementById("evalRun").onclick = async () => {
    const answer = document.getElementById("evalA").value.trim();
    try {
      const body = { question: document.getElementById("evalQ").value.trim() };
      if (answer) body.answer = answer;
      const r = await api("/api/eval/run", { method: "POST", body: JSON.stringify(body) });
      document.getElementById("evalOut").textContent = JSON.stringify(r, null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("regressionRun").onclick = async () => {
    try {
      document.getElementById("regOut").textContent = JSON.stringify(await api("/api/eval/regression", { method: "POST" }), null, 2);
    } catch (e) { toast(e.message, true); }
  };
  document.getElementById("regressionLast").onclick = async () => {
    try {
      document.getElementById("regOut").textContent = JSON.stringify(await api("/api/eval/regression/last"), null, 2);
    } catch (e) { toast(e.message, true); }
  };
}

function bindOps() {
  document.getElementById("loadOps").onclick = async () => {
    try {
      const [costs, cache, traces] = await Promise.all([
        api("/api/admin/costs"),
        api("/api/admin/cache/stats"),
        api("/api/admin/traces?limit=10"),
      ]);
      document.getElementById("opsStats").innerHTML = `
        <div class="stat"><div class="val">$${(costs.totalCost ?? 0).toFixed(4)}</div><div class="lbl">Total cost</div></div>
        <div class="stat"><div class="val">${cache.hits ?? 0}</div><div class="lbl">Cache hits</div></div>
        <div class="stat"><div class="val">${cache.misses ?? 0}</div><div class="lbl">Cache misses</div></div>`;
      document.getElementById("opsTraces").textContent = JSON.stringify(traces, null, 2);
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
      document.getElementById("pageTitle").textContent = s.label;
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
mountPanel("research");
checkHealth();