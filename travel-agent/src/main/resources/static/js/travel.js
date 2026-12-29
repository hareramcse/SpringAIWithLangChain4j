(function () {
	const STAGE_LABELS = {
		INITIALIZED: "Starting",
		SEARCHING: "Searching flights & weather",
		AWAITING_FLIGHT_APPROVAL: "Choose your flight",
		HOTEL_SEARCH: "Finding hotels",
		AWAITING_HOTEL_APPROVAL: "Choose your hotel",
		QUOTATION_READY: "Review quote",
		AWAITING_FINAL_BOOKING_APPROVAL: "Confirm booking",
		BOOKING: "Booking in progress",
		COMPLETED: "Trip confirmed",
		CANCELLED: "Cancelled",
		FAILED: "Failed",
	};

	const STEP_STAGES = [
		["INITIALIZED", "SEARCHING"],
		["AWAITING_FLIGHT_APPROVAL"],
		["HOTEL_SEARCH", "AWAITING_HOTEL_APPROVAL"],
		["QUOTATION_READY", "AWAITING_FINAL_BOOKING_APPROVAL"],
		["BOOKING", "COMPLETED"],
	];

	let workflowId = null;
	let busy = false;

	function $(id) {
		return document.getElementById(id);
	}

	function formatInr(amount) {
		if (amount == null) return "—";
		const n = Number(amount);
		return "₹" + n.toLocaleString("en-IN", { maximumFractionDigits: 0 });
	}

	function formatDateTime(iso) {
		if (!iso) return "—";
		try {
			return new Date(iso).toLocaleString("en-IN", {
				day: "numeric",
				month: "short",
				hour: "2-digit",
				minute: "2-digit",
			});
		} catch {
			return iso;
		}
	}

	function setBusy(on) {
		busy = on;
		const startBtn = $("startBtn");
		if (startBtn) {
			startBtn.disabled = on;
		}
		document.querySelectorAll(".hitl-actions .btn").forEach((b) => {
			b.disabled = on;
		});
	}

	function showToast(msg, isError) {
		const el = $("globalAlert");
		if (!el) return;
		if (!msg) {
			el.classList.add("hidden");
			return;
		}
		el.textContent = msg;
		el.classList.remove("hidden");
		el.classList.toggle("alert--error", !!isError);
	}

	async function api(path, opts) {
		const res = await fetch(path, opts);
		const body = await res.json().catch(() => ({}));
		if (!res.ok) {
			const msg =
				body.message || body.error || body.errorMessage || "Request failed (" + res.status + ")";
			throw new Error(msg);
		}
		return body;
	}

	function activeStepIndex(stage) {
		if (!stage) return 0;
		if (stage === "CANCELLED" || stage === "FAILED") return -1;
		for (let i = 0; i < STEP_STAGES.length; i++) {
			if (STEP_STAGES[i].includes(stage)) return i;
		}
		return 0;
	}

	function renderProgress(stage) {
		const list = $("progressSteps");
		if (!list) return;
		const active = activeStepIndex(stage);
		const labels = ["Search", "Flight", "Hotel", "Review", "Done"];
		list.innerHTML = labels
			.map((label, i) => {
				let cls = "progress__step";
				if (active < 0) cls += "";
				else if (i < active) cls += " progress__step--done";
				else if (i === active) cls += " progress__step--active";
				return (
					'<li class="' +
					cls +
					'" data-short="' +
					label +
					'"><span>' +
					label +
					"</span></li>"
				);
			})
			.join("");
	}

	function renderWeather(weather) {
		const box = $("weatherBlock");
		if (!box) return;
		if (!weather) {
			box.classList.add("hidden");
			return;
		}
		box.classList.remove("hidden");
		box.innerHTML =
			'<h3>Weather at ' +
			escapeHtml(weather.destination) +
			"</h3>" +
			"<p><strong>" +
			escapeHtml(weather.temperatureSummary) +
			"</strong> · " +
			escapeHtml(weather.conditions) +
			"</p>" +
			"<p>Rain chance: <strong>" +
			escapeHtml(String(weather.rainProbabilityPercent)) +
			"%</strong></p>" +
			"<p>" +
			escapeHtml(weather.advisory) +
			"</p>";
	}

	function escapeHtml(s) {
		if (s == null) return "";
		return String(s)
			.replace(/&/g, "&amp;")
			.replace(/</g, "&lt;")
			.replace(/>/g, "&gt;")
			.replace(/"/g, "&quot;");
	}

	function flightOptionLabel(f) {
		const stops = f.stops === 0 ? "non-stop" : f.stops + " stop(s)";
		return (
			escapeHtml(f.airlineName) +
			" " +
			escapeHtml(f.flightNumber) +
			" · " +
			formatDateTime(f.departureTime) +
			" · " +
			stops +
			" · " +
			formatInr(f.price)
		);
	}

	function hotelOptionLabel(h) {
		return (
			escapeHtml(h.hotelName) +
			" · " +
			escapeHtml(h.roomType) +
			" · ★ " +
			h.rating +
			" · " +
			formatInr(h.totalAccommodationCost)
		);
	}

	function buildSelect(selectId, label, items, idKey, labelFn) {
		const options = items
			.map(
				(item) =>
					'<option value="' +
					escapeHtml(String(item[idKey])) +
					'">' +
					labelFn(item) +
					"</option>"
			)
			.join("");
		return (
			'<div class="choice-field">' +
			'<label for="' +
			selectId +
			'">' +
			escapeHtml(label) +
			"</label>" +
			'<select id="' +
			selectId +
			'" class="choice-select">' +
			options +
			"</select></div>"
		);
	}

	function renderQuotation(q) {
		const el = $("quotationBlock");
		if (!el) return;
		if (!q) {
			el.classList.add("hidden");
			return;
		}
		el.classList.remove("hidden");
		el.innerHTML =
			'<table class="summary-table">' +
			"<tr><th>Passengers</th><td>" +
			q.passengers +
			"</td></tr>" +
			"<tr><th>Flights</th><td>" +
			formatInr(q.flightCharges) +
			"</td></tr>" +
			"<tr><th>Hotel</th><td>" +
			formatInr(q.hotelCharges) +
			"</td></tr>" +
			"<tr><th>Taxes & fees</th><td>" +
			formatInr(q.taxes) +
			(q.additionalCharges ? " + " + formatInr(q.additionalCharges) : "") +
			"</td></tr>" +
			"<tr><th>Total</th><td>" +
			formatInr(q.totalAmount) +
			"</td></tr></table>";
	}

	function renderHitl(data) {
		const actions = $("hitlActions");
		const sectionTitle = $("hitlTitle");
		const sectionSub = $("hitlSubtitle");
		const choice = $("choiceBlock");
		if (!actions || !choice) return;

		actions.innerHTML = "";
		choice.innerHTML = "";
		choice.classList.add("hidden");

		const pending = data.pendingHitl;
		if (data.stage === "COMPLETED" && data.bookingReferences) {
			sectionTitle.textContent = "You're all set";
			sectionSub.textContent = "Booking references have been generated.";
			const br = data.bookingReferences;
			choice.classList.remove("hidden");
			choice.innerHTML =
				'<div class="success-banner">' +
				"<h2>Trip booked successfully</h2>" +
				"<p>Flight ref: <strong>" +
				escapeHtml(br.flightBookingRef || "—") +
				"</strong><br/>" +
				"Hotel ref: <strong>" +
				escapeHtml(br.hotelBookingRef || "—") +
				"</strong></p></div>";
			if (data.finalInvoice) renderQuotation(data.finalInvoice);
			return;
		}

		if (data.stage === "CANCELLED") {
			sectionTitle.textContent = "Trip cancelled";
			sectionSub.textContent = "This workflow was stopped. Start a new trip anytime.";
			return;
		}

		if (pending === "FLIGHT" && data.flightOptions?.length) {
			sectionTitle.textContent = "Select a flight";
			sectionSub.textContent = "Choose from the list, then continue or search again.";
			choice.classList.remove("hidden");
			choice.innerHTML = buildSelect(
				"flightSelect",
				"Available flights",
				data.flightOptions,
				"flightId",
				flightOptionLabel
			);
			actions.innerHTML =
				'<button type="button" class="btn btn--primary" id="approveFlightBtn">Continue with this flight</button>' +
				'<button type="button" class="btn btn--danger" id="rejectFlightBtn">Search different flights</button>';
			$("approveFlightBtn").onclick = () => {
				const flightId = $("flightSelect").value;
				return runAction(() =>
					api("/api/travel/" + workflowId + "/flight/approve", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ flightId }),
					})
				);
			};
			$("rejectFlightBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/reject", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ reason: "User rejected flights" }),
					})
				);
			return;
		}

		if (pending === "HOTEL" && data.hotelOptions?.length) {
			sectionTitle.textContent = "Select a hotel";
			sectionSub.textContent = "Choose where you'll stay, then continue.";
			choice.classList.remove("hidden");
			choice.innerHTML = buildSelect(
				"hotelSelect",
				"Available hotels",
				data.hotelOptions,
				"hotelId",
				hotelOptionLabel
			);
			actions.innerHTML =
				'<button type="button" class="btn btn--primary" id="approveHotelBtn">Continue with this hotel</button>' +
				'<button type="button" class="btn btn--danger" id="rejectHotelBtn">Search different hotels</button>';
			$("approveHotelBtn").onclick = () => {
				const hotelId = $("hotelSelect").value;
				const hotel = data.hotelOptions.find((h) => h.hotelId === hotelId);
				return runAction(() =>
					api("/api/travel/" + workflowId + "/hotel/approve", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({
							hotelId,
							roomType: hotel?.roomType,
						}),
					})
				);
			};
			$("rejectHotelBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/reject", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ reason: "User rejected hotels" }),
					})
				);
			return;
		}

		if (pending === "FINAL_BOOKING" && data.quotation) {
			sectionTitle.textContent = "Final review";
			sectionSub.textContent = "Check the breakdown below, then confirm to book.";
			renderQuotation(data.quotation);
			const total = formatInr(data.quotation.totalAmount);
			actions.innerHTML =
				'<button type="button" class="btn btn--success" id="confirmBookBtn">Confirm & pay ' +
				total +
				"</button>" +
				'<button type="button" class="btn btn--secondary" id="cancelBookBtn">Cancel trip</button>';
			$("confirmBookBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/booking/approve", { method: "POST" })
				);
			$("cancelBookBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/reject", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ reason: "User cancelled" }),
					})
				);
			return;
		}

		if (data.selectedFlight) {
			sectionTitle.textContent = STAGE_LABELS[data.stage] || data.stage;
			sectionSub.textContent = "Agents are working on the next step…";
		}
	}

	async function runAction(fn) {
		if (busy) return;
		setBusy(true);
		showToast(null);
		try {
			const data = await fn();
			render(data);
			loadRecentTrips();
		} catch (e) {
			showToast(e.message || String(e), true);
		} finally {
			setBusy(false);
		}
	}

	function render(data) {
		workflowId = data.workflowId;

		$("statusSection").classList.remove("hidden");
		$("startSection").classList.add("hidden");

		$("workflowIdDisplay").textContent = data.workflowId;
		const stageLabel = STAGE_LABELS[data.stage] || data.stage;
		$("stageDisplay").textContent = stageLabel;

		const badge = $("hitlBadge");
		if (data.pendingHitl) {
			badge.textContent = "Action needed";
			badge.className = "badge badge--warn";
		} else if (data.stage === "COMPLETED") {
			badge.textContent = "Complete";
			badge.className = "badge badge--ok";
		} else if (data.stage === "CANCELLED" || data.stage === "FAILED") {
			badge.textContent = data.stage === "FAILED" ? "Failed" : "Cancelled";
			badge.className = "badge badge--muted";
		} else {
			badge.textContent = "In progress";
			badge.className = "badge badge--muted";
		}

		renderProgress(data.stage);
		renderTripCard(data);
		renderAdvisor(data.advisorNotes);
		renderCompare(data);
		renderInvoiceActions(data);
		renderWeather(data.weather);

		if (data.errorMessage) {
			showToast(data.errorMessage, true);
		} else {
			showToast(null);
		}

		if (!data.pendingHitl && data.quotation && data.stage !== "COMPLETED") {
			renderQuotation(data.quotation);
		} else if (data.stage !== "AWAITING_FINAL_BOOKING_APPROVAL" && data.stage !== "COMPLETED") {
			const qb = $("quotationBlock");
			if (qb && data.pendingHitl !== "FINAL_BOOKING") qb.classList.add("hidden");
		}

		renderHitl(data);
	}

	async function initCitySelects() {
		const from = $("source");
		const to = $("destination");
		if (!from || !to) return;
		try {
			const cities = await api("/api/travel/cities");
			cities.forEach((c) => {
				const label = c.name + " (" + c.iata + ")";
				from.appendChild(new Option(label, c.name));
				to.appendChild(new Option(label, c.name));
			});
			from.value = "Bengaluru";
			to.value = "Delhi";
		} catch {
			["Bengaluru", "Delhi"].forEach((n) => {
				from.appendChild(new Option(n, n));
				to.appendChild(new Option(n, n));
			});
		}
	}

	async function loadRecentTrips() {
		const list = $("recentList");
		if (!list) return;
		try {
			const items = await api("/api/travel/recent");
			if (!items.length) {
				list.innerHTML = "<li>No recent trips yet.</li>";
				return;
			}
			list.innerHTML = items
				.map(
					(item) =>
						"<li><span>" +
						escapeHtml(item.routeLabel) +
						" · <small>" +
						escapeHtml(item.stage) +
						"</small></span>" +
						'<button type="button" class="btn btn--secondary btn--sm" data-resume="' +
						escapeHtml(item.workflowId) +
						'">Resume</button></li>'
				)
				.join("");
			list.querySelectorAll("[data-resume]").forEach((btn) => {
				btn.addEventListener("click", () =>
					runAction(() => api("/api/travel/" + btn.getAttribute("data-resume")))
				);
			});
		} catch {
			list.innerHTML = "<li>Could not load recent trips.</li>";
		}
	}

	function renderTripCard(data) {
		const el = $("tripCard");
		if (!el || !data.requirements) return;
		const r = data.requirements;
		let html =
			"<dl>" +
			"<dt>Route</dt><dd>" +
			escapeHtml(r.sourceCity) +
			" → " +
			escapeHtml(r.destinationCity) +
			"</dd>" +
			"<dt>Dates</dt><dd>" +
			escapeHtml(r.departureDate) +
			(r.returnDate ? " – " + escapeHtml(r.returnDate) : "") +
			"</dd>" +
			"<dt>Travellers</dt><dd>" +
			r.passengers +
			" pax · " +
			r.rooms +
			" room(s) · " +
			escapeHtml(r.travelClass) +
			"</dd>";
		if (data.selectedFlight) {
			const f = data.selectedFlight;
			html +=
				"<dt>Flight</dt><dd>" +
				escapeHtml(f.airlineName + " " + f.flightNumber) +
				" · " +
				formatInr(f.price) +
				"</dd>";
		}
		if (data.selectedHotel) {
			const h = data.selectedHotel;
			html +=
				"<dt>Hotel</dt><dd>" +
				escapeHtml(h.hotelName) +
				" · " +
				formatInr(h.totalAccommodationCost) +
				"</dd>";
		}
		if (data.quotation) {
			html += "<dt>Est. total</dt><dd>" + formatInr(data.quotation.totalAmount) + "</dd>";
		}
		html += "</dl>";
		el.innerHTML = html;
	}

	function renderAdvisor(notes) {
		const el = $("advisorBlock");
		if (!el) return;
		if (!notes) {
			el.classList.add("hidden");
			return;
		}
		el.classList.remove("hidden");
		el.textContent = notes;
	}

	function renderCompare(data) {
		const el = $("compareBlock");
		if (!el) return;
		el.innerHTML = "";
		el.classList.add("hidden");
		if (data.pendingHitl === "FLIGHT" && data.flightOptions?.length) {
			const rows = data.flightOptions.slice(0, 3);
			el.innerHTML =
				"<p class=\"panel__subtitle\">Compare (top options)</p>" +
				'<table class="compare-table"><thead><tr><th>Flight</th><th>Depart</th><th>Stops</th><th>Price</th></tr></thead><tbody>' +
				rows
					.map(
						(f) =>
							"<tr><td>" +
							escapeHtml(f.airlineName + " " + f.flightNumber) +
							"</td><td>" +
							formatDateTime(f.departureTime) +
							"</td><td>" +
							f.stops +
							"</td><td>" +
							formatInr(f.price) +
							"</td></tr>"
					)
					.join("") +
				"</tbody></table>";
			el.classList.remove("hidden");
		}
		if (data.pendingHitl === "HOTEL" && data.hotelOptions?.length) {
			const rows = data.hotelOptions.slice(0, 3);
			el.innerHTML =
				"<p class=\"panel__subtitle\">Compare (top options)</p>" +
				'<table class="compare-table"><thead><tr><th>Hotel</th><th>Rating</th><th>Room</th><th>Total</th></tr></thead><tbody>' +
				rows
					.map(
						(h) =>
							"<tr><td>" +
							escapeHtml(h.hotelName) +
							"</td><td>" +
							h.rating +
							"</td><td>" +
							escapeHtml(h.roomType) +
							"</td><td>" +
							formatInr(h.totalAccommodationCost) +
							"</td></tr>"
					)
					.join("") +
				"</tbody></table>";
			el.classList.remove("hidden");
		}
	}

	function renderInvoiceActions(data) {
		const el = $("invoiceActions");
		if (!el) return;
		if (data.stage === "COMPLETED" && data.finalInvoice) {
			el.classList.remove("hidden");
			el.innerHTML =
				'<a class="btn btn--secondary" href="/travel/' +
				escapeHtml(data.workflowId) +
				'/invoice" target="_blank">View / print invoice</a>';
		} else {
			el.classList.add("hidden");
			el.innerHTML = "";
		}
	}

	function initDates() {
		const dep = $("departure");
		const ret = $("return");
		if (!dep || !dep.value) {
			const d = new Date();
			d.setDate(d.getDate() + 14);
			dep.value = d.toISOString().slice(0, 10);
		}
		if (!ret || !ret.value) {
			const r = new Date();
			r.setDate(r.getDate() + 19);
			ret.value = r.toISOString().slice(0, 10);
		}
	}

	document.addEventListener("DOMContentLoaded", () => {
		initCitySelects().then(loadRecentTrips);
		initDates();

		$("startBtn").addEventListener("click", () => {
			const maxBudgetRaw = $("maxBudget").value;
			const minRatingRaw = $("minRating").value;
			const maxStopsRaw = $("maxStops").value;
			const body = {
				sourceCity: $("source").value,
				destinationCity: $("destination").value,
				departureDate: $("departure").value,
				returnDate: $("return").value,
				passengers: Number($("passengers").value) || 1,
				rooms: Number($("rooms").value) || 1,
				travelClass: $("travelClass").value,
				maxBudgetInr: maxBudgetRaw ? Number(maxBudgetRaw) : null,
				minHotelRating: minRatingRaw ? Number(minRatingRaw) : null,
				maxStops: maxStopsRaw !== "" ? Number(maxStopsRaw) : null,
				tripNotes: $("tripNotes").value.trim() || null,
			};
			if (!body.departureDate) {
				showToast("Please choose a departure date.", true);
				return;
			}
			runAction(() =>
				api("/api/travel/start", {
					method: "POST",
					headers: { "Content-Type": "application/json" },
					body: JSON.stringify(body),
				}).then((data) => {
					loadRecentTrips();
					return data;
				})
			);
		});

		$("newTripBtn")?.addEventListener("click", () => {
			workflowId = null;
			$("statusSection").classList.add("hidden");
			$("startSection").classList.remove("hidden");
			showToast(null);
		});
	});
})();