(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const essay = $("essay")?.value?.trim();
		const err = $("error");
		const panel = $("resultPanel");
		if (err) {
			err.classList.add("hidden");
			err.textContent = "";
		}
		if (!essay) {
			if (err) {
				err.textContent = "Enter essay text.";
				err.classList.remove("hidden");
			}
			return;
		}
		$("runBtn").disabled = true;
		try {
			const res = await fetch("/api/essay/run", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ essay: essay }),
			});
			const body = await res.json();
			if (!res.ok) {
				throw new Error(body.message || body.error || res.statusText);
			}
			$("finalSummary").textContent = body.overallFeedback || "";
			const scores = [
				body.languageScore != null ? "language " + body.languageScore : null,
				body.analysisScore != null ? "analysis " + body.analysisScore : null,
				body.clarityScore != null ? "clarity " + body.clarityScore : null,
			]
				.filter(Boolean)
				.join(" · ");
			$("meta").textContent =
				"Average score: " +
				(body.avgScore != null ? body.avgScore : "—") +
				(scores ? " (" + scores + ")" : "");
			renderSteps(body);
			panel?.classList.remove("hidden");
		} catch (e) {
			if (err) {
				err.textContent = e.message || String(e);
				err.classList.remove("hidden");
			}
		} finally {
			$("runBtn").disabled = false;
		}
	});

	function renderSteps(body) {
		const el = $("steps");
		if (!el) return;
		const steps = body.steps || [];
		if (!steps.length) {
			el.innerHTML = "<p>No steps recorded.</p>";
			return;
		}
		let html =
			'<table class="rounds"><thead><tr><th>Step</th><th>Phase</th><th>Graph node</th><th>Score</th><th>Detail</th></tr></thead><tbody>';
		for (const s of steps) {
			const phaseLabel = s.phase === "parallel" ? "Parallel" : "Join";
			const phaseCls = s.phase === "parallel" ? "phase--parallel" : "phase--join";
			html +=
				"<tr><td>" +
				s.step +
				'</td><td class="' +
				phaseCls +
				'">' +
				escapeHtml(phaseLabel) +
				"</td><td><code>" +
				escapeHtml(s.graphNode || "") +
				"</code></td><td>" +
				(s.score != null ? escapeHtml(String(s.score)) : "—") +
				"</td><td>" +
				escapeHtml(s.detail || s.title || "—") +
				"</td></tr>";
		}
		html += "</tbody></table>";
		el.innerHTML = html;
	}

	function escapeHtml(s) {
		return String(s)
			.replace(/&/g, "&amp;")
			.replace(/</g, "&lt;")
			.replace(/>/g, "&gt;")
			.replace(/"/g, "&quot;");
	}
})();