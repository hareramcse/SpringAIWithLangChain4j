(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const err = $("error");
		const panel = $("resultPanel");
		if (err) {
			err.classList.add("hidden");
			err.textContent = "";
		}
		$("runBtn").disabled = true;
		try {
			const res = await fetch("/api/moderation/run", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({
					postContent: $("post")?.value || "",
					userReputation: $("reputation")?.value || "new_user",
				}),
			});
			const body = await res.json();
			if (!res.ok) {
				throw new Error(body.message || body.error || res.statusText);
			}
			$("finalResult").textContent = body.result || "";
			$("meta").textContent =
				"content_flag: " +
				(body.contentFlag || "—") +
				" · routed to: " +
				(body.routedNode || "—");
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
			'<table class="rounds"><thead><tr><th>Step</th><th>Phase</th><th>Graph node</th><th>Action</th><th>Detail</th></tr></thead><tbody>';
		for (const s of steps) {
			const phaseCls =
				s.phase === "route" ? "phase--route" : s.phase === "classify" ? "phase--classify" : "phase--prepare";
			html +=
				"<tr><td>" +
				s.step +
				'</td><td class="' +
				phaseCls +
				'">' +
				escapeHtml(capitalize(s.phase)) +
				"</td><td><code>" +
				escapeHtml(s.graphNode || "") +
				"</code></td><td>" +
				escapeHtml(s.title || "") +
				"</td><td>" +
				escapeHtml(s.detail || "—") +
				"</td></tr>";
		}
		html += "</tbody></table>";
		el.innerHTML = html;
	}

	function capitalize(s) {
		if (!s) return "";
		return s.charAt(0).toUpperCase() + s.slice(1);
	}

	function escapeHtml(s) {
		return String(s)
			.replace(/&/g, "&amp;")
			.replace(/</g, "&lt;")
			.replace(/>/g, "&gt;")
			.replace(/"/g, "&quot;");
	}
})();