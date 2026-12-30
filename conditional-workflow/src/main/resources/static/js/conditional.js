(function () {
	const $ = (id) => document.getElementById(id);

	$("runBtn")?.addEventListener("click", async () => {
		const err = $("error");
		const out = $("out");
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
			out.textContent =
				"Flag: " +
				body.contentFlag +
				"\n\n" +
				body.formattedPost +
				"\n\n" +
				body.result;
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