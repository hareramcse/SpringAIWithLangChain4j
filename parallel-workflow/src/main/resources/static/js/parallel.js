(function () {
	const $ = (id) => document.getElementById(id);

	function showError(msg) {
		const err = $("error");
		if (!err) return;
		if (msg) {
			err.textContent = msg;
			err.classList.remove("hidden");
		} else {
			err.textContent = "";
			err.classList.add("hidden");
		}
	}

	async function post(path, body) {
		const res = await fetch(path, {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify(body),
		});
		const data = await res.json().catch(() => ({}));
		if (!res.ok) {
			throw new Error(data.message || data.error || res.statusText);
		}
		return data;
	}

	document.querySelectorAll("button[data-run]").forEach((btn) => {
		btn.addEventListener("click", async () => {
			const kind = btn.getAttribute("data-run");
			showError("");
			btn.disabled = true;
			try {
				if (kind === "employee") {
					const body = await post("/api/workflows/employee", {
						employeeName: $("empName")?.value?.trim() || "",
						monthlySalary: parseInt($("monthly")?.value || "0", 10),
						workingDays: parseInt($("workingDays")?.value || "0", 10),
						completedProjects: parseInt($("projects")?.value || "0", 10),
					});
					const out = $("out-employee");
					out.textContent =
						"Yearly: " +
						body.yearlySalary +
						" · Bonus: " +
						body.bonusAmount +
						" · Projects: " +
						body.projectStatus +
						"\n\n" +
						body.summary;
					out.classList.remove("hidden");
				} else if (kind === "essay") {
					const essay = $("essay")?.value?.trim();
					if (!essay) {
						showError("Enter essay text.");
						return;
					}
					const body = await post("/api/workflows/essay", { essay: essay });
					const out = $("out-essay");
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
				}
			} catch (e) {
				showError(e.message || String(e));
			} finally {
				btn.disabled = false;
			}
		});
	});
})();