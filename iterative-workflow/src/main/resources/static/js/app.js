(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const topic = $("topic")?.value?.trim();
		const maxIteration = parseInt($("maxIteration")?.value || "5", 10);
		const err = $("error");
		const panel = $("resultPanel");
		if (err) {
			err.classList.add("hidden");
			err.textContent = "";
		}
		if (!topic) {
			if (err) {
				err.textContent = "Enter a topic.";
				err.classList.remove("hidden");
			}
			return;
		}
		$("runBtn").disabled = true;
		try {
			const res = await fetch("/api/posts/run", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ topic: topic, maxIteration: maxIteration }),
			});
			const body = await res.json();
			if (!res.ok) {
				throw new Error(body.message || body.error || res.statusText);
			}
			$("finalPost").textContent = body.finalPost || "";
			$("meta").textContent =
				"Last evaluation: " +
				body.evaluation +
				" · iteration " +
				body.iteration +
				"/" +
				body.maxIteration +
				" · " +
				(body.evaluationHistory?.length || 0) +
				" evaluate pass(es)";
			renderRounds(body);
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

	function renderRounds(body) {
		const el = $("rounds");
		if (!el) return;
		const posts = body.postHistory || [];
		const feedbacks = body.feedbackHistory || [];
		const evals = body.evaluationHistory || [];
		const n = Math.max(posts.length, feedbacks.length, evals.length);
		if (!n) {
			el.innerHTML = "<p>No rounds.</p>";
			return;
		}
		let html = '<table class="rounds"><thead><tr><th>#</th><th>Verdict</th><th>Post (evaluated)</th><th>Feedback</th></tr></thead><tbody>';
		for (let i = 0; i < n; i++) {
			const verdict = evals[i] != null ? evals[i] : "—";
			const cls = verdict === "APPROVED" ? "verdict--ok" : "verdict--warn";
			html +=
				"<tr><td>" +
				(i + 1) +
				'</td><td class="' +
				cls +
				'">' +
				escapeHtml(String(verdict)) +
				"</td><td>" +
				escapeHtml(posts[i] || "—") +
				"</td><td>" +
				escapeHtml(feedbacks[i] || "—") +
				"</td></tr>";
		}
		html += "</tbody></table>";
		el.innerHTML = html;
	}

	function escapeHtml(s) {
		return s
			.replace(/&/g, "&amp;")
			.replace(/</g, "&lt;")
			.replace(/>/g, "&gt;")
			.replace(/"/g, "&quot;");
	}
})();