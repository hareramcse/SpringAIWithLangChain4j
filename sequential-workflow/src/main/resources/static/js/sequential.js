(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const title = $("title")?.value?.trim();
		const err = $("error");
		const out = $("out");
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
			out.textContent =
				"--- Outline ---\n" +
				(body.outline || "") +
				"\n\n--- Blog ---\n" +
				(body.content || "");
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