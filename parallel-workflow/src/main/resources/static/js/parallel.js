(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const essay = $("essay")?.value?.trim();
		const err = $("error");
		const out = $("out");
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
			out.textContent =
				"Scores: " +
				(body.individualScores || []).join(", ") +
				" · Average: " +
				body.avgScore +
				"\n\n--- Overall ---\n" +
				(body.overallFeedback || "") +
				"\n\n--- Language ---\n" +
				(body.languageFeedback || "") +
				"\n\n--- Analysis ---\n" +
				(body.analysisFeedback || "") +
				"\n\n--- Clarity ---\n" +
				(body.clarityFeedback || "");
			out.classList.remove("hidden");
		} catch (e) {
			if (err) {
				err.textContent = e.message || String(e);
				err.classList.remove("hidden");
			}
		} finally {
			$("runBtn").disabled = false;
		}
	});
})();