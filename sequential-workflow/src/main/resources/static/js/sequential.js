(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const title = $("title")?.value?.trim();
		const err = $("error");
		const panel = $("resultPanel");
		if (err) {
			err.classList.add("hidden");
			err.textContent = "";
		}
		if (!title) {
			if (err) {
				err.textContent = "Enter a title.";
				err.classList.remove("hidden");
			}
			return;
		}
		$("runBtn").disabled = true;
		try {
			const res = await fetch("/api/blog/run", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ title: title }),
			});
			const body = await res.json();
			if (!res.ok) {
				throw new Error(body.message || body.error || res.statusText);
			}
			$("finalContent").textContent = body.content || "";
			$("meta").textContent =
				"Title: \"" + (body.title || "") + "\" · 2 sequential LLM nodes (outline → blog)";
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
			html +=
				"<tr><td>" +
				s.step +
				'</td><td class="phase--seq">' +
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