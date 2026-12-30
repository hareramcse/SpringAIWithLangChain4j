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
				if (kind === "temperature") {
					const c = parseFloat($("celsius")?.value || "0");
					const body = await post("/api/workflows/temperature", { tempCelsius: c });
					const out = $("out-temperature");
					out.textContent =
						c +
						" °C → " +
						body.tempFahrenheit +
						" °F · " +
						body.weatherStatus;
					out.classList.remove("hidden");
				} else if (kind === "qa") {
					const q = $("question")?.value?.trim();
					if (!q) {
						showError("Enter a question.");
						return;
					}
					const body = await post("/api/workflows/qa", { question: q });
					const out = $("out-qa");
					out.textContent = body.answer || "";
					out.classList.remove("hidden");
				} else if (kind === "blog") {
					const title = $("title")?.value?.trim();
					if (!title) {
						showError("Enter a title.");
						return;
					}
					const body = await post("/api/workflows/blog", { title: title });
					const out = $("out-blog");
					out.textContent =
						"--- Outline ---\n" +
						(body.outline || "") +
						"\n\n--- Blog ---\n" +
						(body.content || "");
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