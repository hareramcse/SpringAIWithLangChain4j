(function () {
	const STAGE_LABELS = {
		INITIALIZED: "Starting",
		SEARCHING: "Searching flights",
		AWAITING_FLIGHT_APPROVAL: "Choose flight",
		AWAITING_HOTEL_OPT_IN: "Hotel?",
		AWAITING_HOTEL_REQUIREMENTS: "Describe hotel",
		HOTEL_SEARCH: "Searching hotels",
		AWAITING_HOTEL_APPROVAL: "Choose hotel",
		QUOTATION_READY: "Invoice",
		AWAITING_FINAL_BOOKING_APPROVAL: "Confirm invoice",
		BOOKING: "Booking",
		COMPLETED: "Confirmed",
		CANCELLED: "Cancelled",
		FAILED: "Failed",
	};

	const STEP_STAGES = [
		["INITIALIZED", "SEARCHING", "AWAITING_FLIGHT_APPROVAL"],
		["AWAITING_HOTEL_OPT_IN", "AWAITING_HOTEL_REQUIREMENTS", "HOTEL_SEARCH", "AWAITING_HOTEL_APPROVAL"],
		["QUOTATION_READY", "AWAITING_FINAL_BOOKING_APPROVAL"],
		["BOOKING", "COMPLETED"],
	];

	const TERMINAL_STAGES = new Set(["COMPLETED", "CANCELLED", "FAILED"]);

	let workflowId = null;
	let currentStage = null;
	let busy = false;

	function isResumableStage(stage) {
		return stage && !TERMINAL_STAGES.has(stage);
	}

	function $(id) {
		return document.getElementById(id);
	}

	function formatInr(amount) {
		if (amount == null) return "—";
		const n = Number(amount);
		return "₹" + n.toLocaleString("en-IN", { maximumFractionDigits: 0 });
	}

	function formatHotelRating(rating) {
		const n = Number(rating);
		if (!Number.isFinite(n)) return "—";
		const clamped = Math.min(5, Math.max(1, n));
		return "★ " + clamped.toFixed(1);
	}

	function hotelDisplayName(hotel, index) {
		const raw = hotel.hotelName || hotel.title || hotel.name;
		if (raw != null && String(raw).trim()) return String(raw).trim();
		return "Hotel " + (index + 1);
	}

	function shortHotelLocation(location) {
		if (!location) return "";
		const s = String(location);
		const dash = s.indexOf("—");
		return dash >= 0 ? s.substring(0, dash).trim() : s.length > 48 ? s.substring(0, 48).trim() + "…" : s;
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
		["startContinueBtn", "hitlContinueBtn"].forEach((id) => {
			const b = $(id);
			if (b) b.disabled = on;
		});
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
		const text = await res.text();
		let body = {};
		if (text) {
			try {
				body = JSON.parse(text);
			} catch {
				body = {};
			}
		}
		if (!res.ok) {
			const msg =
				body.message ||
				body.error ||
				body.errorMessage ||
				(res.status === 404
					? "API not found — run the travel-agent app (development profile) on this port"
					: null) ||
				(res.status === 500
					? "Server error — check app logs (DB running? use SPRING_PROFILES_ACTIVE=development)"
					: null) ||
				"Request failed (" + res.status + ")";
			throw new Error(msg);
		}
		return body;
	}

	function escapeHtml(s) {
		if (s == null) return "";
		return String(s)
			.replace(/&/g, "&amp;")
			.replace(/</g, "&lt;")
			.replace(/>/g, "&gt;")
			.replace(/"/g, "&quot;");
	}

	function activeStepIndex(stage) {
		if (!stage) return 0;
		if (stage === "CANCELLED" || stage === "FAILED") return -1;
		for (let i = 0; i < STEP_STAGES.length; i++) {
			if (STEP_STAGES[i].includes(stage)) return i;
		}
		return 0;
	}

	function renderProgress(stage, pendingHitl) {
		const list = $("progressSteps");
		if (!list) return;
		let active = activeStepIndex(stage);
		if (pendingHitl === "FINAL_BOOKING") active = 2;
		const labels = ["Flight", "Hotel", "Invoice", "Done"];
		list.innerHTML = labels
			.map((label, i) => {
				let cls = "progress__step";
				if (active >= 0 && i < active) cls += " progress__step--done";
				else if (active >= 0 && i === active) cls += " progress__step--active";
				return '<li class="' + cls + '"><span>' + label + "</span></li>";
			})
			.join("");
	}

	function showWeatherForStep(pending) {
		return pending === "FLIGHT";
	}

	function renderWeather(weather, pending) {
		const box = $("weatherBlock");
		if (!box) return;
		if (!weather || !showWeatherForStep(pending)) {
			box.classList.add("hidden");
			return;
		}
		box.classList.remove("hidden");
		let sub = "";
		if (weather.rainProbabilityPercent != null) {
			sub = " · Rain chance " + weather.rainProbabilityPercent + "%";
		}
		box.innerHTML =
			"<h3>Weather at " +
			escapeHtml(weather.destination) +
			"</h3><p><strong>" +
			escapeHtml(weather.temperatureSummary) +
			"</strong> · " +
			escapeHtml(weather.conditions) +
			sub +
			"</p>" +
			(weather.advisory
				? '<p class="panel__subtitle" style="margin:0.5rem 0 0">' +
				  escapeHtml(weather.advisory) +
				  "</p>"
				: "");
	}

	function buildFlightResultsTable(flights, hint) {
		if (!flights.length) {
			const msg =
				hint ||
				"No flights match your criteria. Start a new search with broader preferences (nearer date, higher budget, or allow a stop).";
			return '<p class="panel__subtitle">' + escapeHtml(msg) + "</p>";
		}
		let html = "";
		if (hint) {
			html += '<p class="panel__subtitle">' + escapeHtml(hint) + "</p>";
		}
		html +=
			'<table class="compare-table results-table"><thead><tr>' +
			"<th></th><th>Airline</th><th>Depart</th><th>Stops</th><th>Price (est.)</th></tr></thead><tbody>";
		flights.forEach((f, i) => {
			html +=
				"<tr><td><input type=\"radio\" name=\"flightPick\" id=\"flightPick_" +
				i +
				"\" value=\"" +
				escapeHtml(f.flightId) +
				"\"" +
				(i === 0 ? " checked" : "") +
				"/></td><td><label for=\"flightPick_" +
				i +
				'">' +
				escapeHtml(f.airlineName + " " + f.flightNumber) +
				"</label></td><td>" +
				formatDateTime(f.departureTime) +
				"</td><td>" +
				(f.stops === 0 ? "Non-stop" : f.stops) +
				"</td><td>" +
				formatInr(f.price) +
				"</td></tr>";
		});
		return html + "</tbody></table>";
	}

	function buildHotelResultsTable(hotels) {
		if (!hotels.length) {
			return '<p class="panel__subtitle">No hotels match your criteria. Try different preferences.</p>';
		}
		let html =
			'<table class="compare-table results-table"><thead><tr>' +
			"<th></th><th>Hotel</th><th>Rating</th><th>Room</th><th>Total</th></tr></thead><tbody>";
		hotels.forEach((h, i) => {
			html +=
				"<tr><td><input type=\"radio\" name=\"hotelPick\" id=\"hotelPick_" +
				i +
				"\" value=\"" +
				escapeHtml(h.hotelId) +
				"\"" +
				(i === 0 ? " checked" : "") +
				"/></td><td><label for=\"hotelPick_" +
				i +
				'">' +
				escapeHtml(hotelDisplayName(h, i)) +
				(h.location
					? '<div class="hotel-location">' + escapeHtml(shortHotelLocation(h.location)) + "</div>"
					: "") +
				"</label></td><td>" +
				formatHotelRating(h.rating) +
				"</td><td>" +
				escapeHtml(h.roomType) +
				"</td><td>" +
				formatInr(h.totalAccommodationCost) +
				"</td></tr>";
		});
		return html + "</tbody></table>";
	}

	function selectedRadio(name) {
		const el = document.querySelector('input[name="' + name + '"]:checked');
		return el ? el.value : null;
	}

	function backButtonHtml() {
		return '<button type="button" class="btn btn--secondary" id="stepBackBtn">Back</button>';
	}

	function showEditTripSearch(data) {
		if (!data) return;
		workflowId = data.workflowId;
		setBusy(false);
		if (data.tripNotes && $("tripNotes")) {
			$("tripNotes").value = data.tripNotes;
		}
		$("statusSection")?.classList.add("hidden");
		$("startSection")?.classList.remove("hidden");
		const btn = $("startContinueBtn");
		if (btn) btn.textContent = "Search flights";
		showToast(null);
	}

	function goToStartSearch() {
		workflowId = null;
		currentStage = null;
		setBusy(false);
		$("statusSection")?.classList.add("hidden");
		$("startSection")?.classList.remove("hidden");
		const notes = $("tripNotes");
		if (notes) notes.value = "";
		const btn = $("startContinueBtn");
		if (btn) btn.textContent = "Search flights";
		showToast(null);
		const qb = $("quotationBlock");
		if (qb) {
			qb.classList.add("hidden");
			qb.innerHTML = "";
		}
	}

	function cancelAndRestart() {
		if (!workflowId) {
			goToStartSearch();
			return Promise.resolve();
		}
		return api("/api/travel/" + workflowId + "/cancel", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({ reason: "User went back to search" }),
		}).then(() => {
			goToStartSearch();
			loadRecentTrips();
		});
	}

	function wireBack(handler) {
		const btn = $("stepBackBtn");
		if (btn) btn.onclick = handler;
	}

	function renderInvoiceSummary(q, opts) {
		const el = $("quotationBlock");
		if (!el) return;
		if (!q) {
			el.classList.add("hidden");
			el.innerHTML = "";
			return;
		}
		const flightOnly = opts && opts.flightOnly;
		const finalPaid = opts && opts.finalPaid;
		let rows =
			"<tr><th>Passengers</th><td>" +
			q.passengers +
			"</td></tr>" +
			"<tr><th>Flight</th><td>" +
			formatInr(q.flightCharges) +
			"</td></tr>";
		if (!flightOnly && q.hotelCharges > 0) {
			rows += "<tr><th>Hotel</th><td>" + formatInr(q.hotelCharges) + "</td></tr>";
		}
		rows +=
			"<tr><th>Taxes &amp; fees</th><td>" +
			formatInr(q.taxes) +
			(q.additionalCharges ? " + " + formatInr(q.additionalCharges) : "") +
			"</td></tr>" +
			"<tr><th>Total</th><td><strong>" +
			formatInr(q.totalAmount) +
			"</strong></td></tr>";
		el.classList.remove("hidden");
		el.innerHTML =
			"<h3 class=\"panel__title\" style=\"margin-top:0\">" +
			(finalPaid ? "Invoice" : "Invoice summary") +
			"</h3>" +
			'<table class="summary-table">' +
			rows +
			"</table>";
	}

	function hideInvoiceSummary() {
		const el = $("quotationBlock");
		if (el) {
			el.classList.add("hidden");
			el.innerHTML = "";
		}
	}

	function renderHitl(data) {
		const actions = $("hitlActions");
		const sectionTitle = $("hitlTitle");
		const sectionSub = $("hitlSubtitle");
		const choice = $("choiceBlock");
		const nl = $("hitlNlBlock");
		if (!actions || !choice) return;

		actions.innerHTML = "";
		choice.innerHTML = "";
		choice.classList.add("hidden");
		nl?.classList.add("hidden");
		hideInvoiceSummary();

		const pending = data.pendingHitl;

		if (data.stage === "COMPLETED" && data.bookingReferences) {
			sectionTitle.textContent = "Booking confirmed";
			sectionSub.textContent = "";
			const br = data.bookingReferences;
			choice.classList.remove("hidden");
			choice.innerHTML =
				'<div class="success-banner"><p>Flight ref: <strong>' +
				escapeHtml(br.flightBookingRef || "—") +
				"</strong></p>" +
				(br.hotelBooked
					? "<p>Hotel ref: <strong>" + escapeHtml(br.hotelBookingRef || "—") + "</strong></p>"
					: "") +
				"</div>";
			if (data.finalInvoice) {
				renderInvoiceSummary(data.finalInvoice, {
					flightOnly: !br.hotelBooked,
					finalPaid: true,
				});
			}
			return;
		}

		if (data.stage === "CANCELLED") {
			sectionTitle.textContent = "Cancelled";
			sectionSub.textContent = "This trip was cancelled.";
			return;
		}

		if (data.stage === "FAILED") {
			sectionTitle.textContent = "Search failed";
			sectionSub.textContent =
				data.errorMessage ||
				"Flight or weather search failed. Check AVIATIONSTACK_API_KEY, TAVILY_API_KEY, and WEATHER_API_KEY in .env, then start a new trip.";
			actions.innerHTML =
				'<button type="button" class="btn btn--primary" id="failedNewTripBtn">New trip</button>';
			$("failedNewTripBtn")?.addEventListener("click", () => goToStartSearch());
			return;
		}

		if (pending === "FLIGHT") {
			sectionTitle.textContent = "Choose your flight";
			sectionSub.textContent = "Select one option, then confirm. (Hotels come in the next step.)";
			choice.classList.remove("hidden");
			choice.innerHTML = buildFlightResultsTable(
				data.flightOptions || [],
				data.flightIndicativeNote || null
			);
			actions.innerHTML =
				backButtonHtml() +
				(data.flightOptions?.length
					? '<button type="button" class="btn btn--primary" id="confirmFlightBtn">Confirm flight</button>'
					: "") +
				'<button type="button" class="btn btn--danger" id="cancelTripBtn">Cancel trip</button>';
			wireBack(() => showEditTripSearch(data));
			$("confirmFlightBtn")?.addEventListener("click", () => {
				const id = selectedRadio("flightPick");
				if (!id) {
					showToast("Select a flight.", true);
					return;
				}
				runAction(() =>
					api("/api/travel/" + workflowId + "/flight/approve", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ flightId: id }),
					})
				);
			});
			const cancelTripBtn = $("cancelTripBtn");
			if (cancelTripBtn) {
				cancelTripBtn.onclick = () =>
					runAction(() =>
						api("/api/travel/" + workflowId + "/cancel", {
							method: "POST",
							headers: { "Content-Type": "application/json" },
							body: JSON.stringify({ reason: "User cancelled" }),
						})
					);
			}
			return;
		}

		if (pending === "HOTEL_OPT_IN") {
			sectionTitle.textContent = "Add a hotel?";
			const dest = data.requirements?.destinationCity || "your destination";
			sectionSub.textContent = "Your flight is saved. Do you want to search for a hotel in " + dest + "?";
			actions.innerHTML =
				backButtonHtml() +
				'<button type="button" class="btn btn--primary" id="hotelYesBtn">Yes, find hotels</button>' +
				'<button type="button" class="btn btn--secondary" id="hotelNoBtn">No, continue to invoice</button>';
			wireBack(() =>
				runAction(() => api("/api/travel/" + workflowId + "/back", { method: "POST" }))
			);
			$("hotelYesBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/hotel/opt-in", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ wantHotel: true }),
					})
				);
			$("hotelNoBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/hotel/opt-in", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ wantHotel: false }),
					})
				);
			return;
		}

		if (pending === "HOTEL_REQUIREMENTS") {
			sectionTitle.textContent = "Describe your hotel";
			sectionSub.textContent = "Tell us rating, budget, and style — we'll list matching hotels next.";
			nl?.classList.remove("hidden");
			const label = $("hitlMessageLabel");
			if (label) label.classList.add("hidden");
			actions.innerHTML = backButtonHtml();
			wireBack(() =>
				runAction(() => api("/api/travel/" + workflowId + "/back", { method: "POST" }))
			);
			if ($("hitlContinueBtn")) {
				$("hitlContinueBtn").onclick = () => {
					const msg = $("hitlMessage")?.value?.trim();
					if (!msg) {
						showToast("Describe your hotel first.", true);
						return;
					}
					runAction(() =>
						api("/api/travel/" + workflowId + "/hotel/requirements", {
							method: "POST",
							headers: { "Content-Type": "application/json" },
							body: JSON.stringify({ message: msg }),
						})
					);
				};
			}
			return;
		}

		if (pending === "HOTEL") {
			sectionTitle.textContent = "Choose your hotel";
			sectionSub.textContent = "Select a room, then confirm.";
			choice.classList.remove("hidden");
			choice.innerHTML = buildHotelResultsTable(data.hotelOptions || []);
			actions.innerHTML =
				backButtonHtml() +
				(data.hotelOptions?.length
					? '<button type="button" class="btn btn--primary" id="confirmHotelBtn">Confirm hotel</button>'
					: "") +
				'<button type="button" class="btn btn--danger" id="cancelTripBtn">Cancel trip</button>';
			wireBack(() =>
				runAction(() => api("/api/travel/" + workflowId + "/back", { method: "POST" }))
			);
			$("confirmHotelBtn")?.addEventListener("click", () => {
				const id = selectedRadio("hotelPick");
				if (!id) {
					showToast("Select a hotel.", true);
					return;
				}
				runAction(() =>
					api("/api/travel/" + workflowId + "/hotel/approve", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ hotelId: id, roomType: null }),
					})
				);
			});
			const cancelTripBtnHotel = $("cancelTripBtn");
			if (cancelTripBtnHotel) {
				cancelTripBtnHotel.onclick = () =>
					runAction(() =>
						api("/api/travel/" + workflowId + "/cancel", {
							method: "POST",
							headers: { "Content-Type": "application/json" },
							body: JSON.stringify({ reason: "User cancelled" }),
						})
					);
			}
			return;
		}

		if (pending === "FINAL_BOOKING" && data.quotation) {
			sectionTitle.textContent = "Review & pay";
			sectionSub.textContent =
				data.hotelWanted === false
					? "Confirm payment for your flight."
					: "Confirm payment for your flight and hotel.";
			renderInvoiceSummary(data.quotation, {
				flightOnly: data.hotelWanted === false,
				finalPaid: false,
			});
			const total = formatInr(data.quotation.totalAmount);
			actions.innerHTML =
				backButtonHtml() +
				'<button type="button" class="btn btn--success" id="confirmBookBtn">Confirm & pay ' +
				total +
				"</button>" +
				'<button type="button" class="btn btn--secondary" id="cancelBookBtn">Cancel</button>';
			wireBack(() => {
				if (data.hotelWanted === false) {
					if (confirm("Go back to change hotel choice? This cancels the current trip.")) {
						cancelAndRestart();
					}
				} else {
					runAction(() => api("/api/travel/" + workflowId + "/back", { method: "POST" }));
				}
			});
			$("confirmBookBtn").onclick = () =>
				runAction(() => api("/api/travel/" + workflowId + "/booking/approve", { method: "POST" }));
			$("cancelBookBtn").onclick = () =>
				runAction(() =>
					api("/api/travel/" + workflowId + "/cancel", {
						method: "POST",
						headers: { "Content-Type": "application/json" },
						body: JSON.stringify({ reason: "Cancelled at invoice" }),
					})
				);
		}
	}

	async function runAction(fn) {
		if (busy) return;
		setBusy(true);
		showToast(null);
		try {
			const data = await fn();
			if (data) render(data);
			loadRecentTrips();
		} catch (e) {
			showToast(e.message || String(e), true);
		} finally {
			setBusy(false);
		}
	}

	function render(data) {
		workflowId = data.workflowId;
		currentStage = data.stage;
		$("statusSection").classList.remove("hidden");
		$("startSection").classList.add("hidden");

		const refBlock = $("tripReferenceBlock");
		const showTripReference =
			data.stage === "COMPLETED" || (data.selectedFlight && data.pendingHitl !== "FLIGHT");
		if (refBlock) {
			refBlock.classList.toggle("hidden", !showTripReference);
		}
		if ($("workflowIdDisplay")) {
			$("workflowIdDisplay").textContent = data.workflowId || "";
		}
		$("stageDisplay").textContent = STAGE_LABELS[data.stage] || data.stage;

		const badge = $("hitlBadge");
		if (data.pendingHitl) {
			badge.textContent = "Action needed";
			badge.className = "badge badge--warn";
		} else if (data.stage === "COMPLETED") {
			badge.textContent = "Complete";
			badge.className = "badge badge--ok";
		} else {
			badge.className = "badge badge--muted";
			badge.textContent = data.stage === "CANCELLED" ? "Cancelled" : "In progress";
		}

		renderProgress(data.stage, data.pendingHitl);
		renderTripCard(data);
		renderAdvisor(data);
		renderStepHints(data);
		renderWeather(data.weather, data.pendingHitl);
		if (data.errorMessage) showToast(data.errorMessage, true);

		if (data.pendingHitl !== "FINAL_BOOKING" && data.stage !== "COMPLETED") {
			hideInvoiceSummary();
		}

		renderHitl(data);
		renderInvoiceActions(data);
	}

	function renderStepHints(data) {
		const g = $("hitlGuidance");
		const i = $("hitlInterpretation");
		if (g) g.classList.add("hidden");
		if (i) {
			if (data.stepSummary && (data.pendingHitl === "HOTEL_REQUIREMENTS" || data.pendingHitl === "HOTEL")) {
				i.textContent = data.stepSummary;
				i.classList.remove("hidden");
			} else {
				i.classList.add("hidden");
			}
		}
	}

	function renderTripCard(data) {
		const el = $("tripCard");
		if (!el || !data.requirements) return;
		const r = data.requirements;
		const pending = data.pendingHitl;
		let html =
			"<dl><dt>Route</dt><dd>" +
			escapeHtml(r.sourceCity) +
			" → " +
			escapeHtml(r.destinationCity) +
			"</dd><dt>Depart</dt><dd>" +
			escapeHtml(r.departureDate) +
			(r.returnDate ? " – " + escapeHtml(r.returnDate) : "") +
			"</dd>";

		if (pending === "FLIGHT") {
			html +=
				"<dt>Travellers</dt><dd>" +
				r.passengers +
				" · " +
				escapeHtml(r.travelClass) +
				"</dd>";
			if (r.maxBudgetInr) html += "<dt>Max flight fare</dt><dd>" + formatInr(r.maxBudgetInr) + "</dd>";
			if (r.maxStops != null) {
				html += "<dt>Stops</dt><dd>" + (r.maxStops === 0 ? "Non-stop" : "≤ " + r.maxStops) + "</dd>";
			}
		} else if (data.selectedFlight) {
			const f = data.selectedFlight;
			html +=
				"<dt>Flight</dt><dd>" +
				escapeHtml(f.airlineName + " " + f.flightNumber) +
				" · " +
				formatInr(f.price) +
				"</dd>";
		}

		if (pending === "HOTEL" || pending === "HOTEL_REQUIREMENTS" || pending === "FINAL_BOOKING") {
			if (r.minHotelRating) html += "<dt>Hotel rating</dt><dd>★ " + r.minHotelRating + "+</dd>";
			if (r.hotelMaxBudgetInr) {
				html += "<dt>Hotel budget</dt><dd>" + formatInr(r.hotelMaxBudgetInr) + "</dd>";
			}
		}

		if (data.selectedHotel && (pending === "FINAL_BOOKING" || data.stage === "COMPLETED")) {
			html +=
				"<dt>Hotel</dt><dd>" +
				escapeHtml(hotelDisplayName(data.selectedHotel, 0)) +
				" · " +
				formatInr(data.selectedHotel.totalAccommodationCost) +
				"</dd>";
		}

		html += "</dl>";
		el.innerHTML = html;
	}

	function renderAdvisor(data) {
		const el = $("advisorBlock");
		if (!el) return;
		const pending = data.pendingHitl;
		if (!data.advisorNotes || pending === "FLIGHT" || pending === "HOTEL_OPT_IN") {
			el.classList.add("hidden");
			return;
		}
		el.classList.remove("hidden");
		el.textContent = data.advisorNotes;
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

	async function loadRecentTrips() {
		const list = $("recentList");
		if (!list) return;
		try {
			const items = await api("/api/travel/recent");
			list.innerHTML = items.length
				? items
						.map((item) => {
							const resumable =
								item.resumable !== false && isResumableStage(item.stage);
							const statusLabel =
								STAGE_LABELS[item.stage] || item.stage || "Trip";
							if (!resumable) {
								return (
									"<li><span>" +
									escapeHtml(item.routeLabel) +
									'</span><span class="badge badge--ok">' +
									escapeHtml(statusLabel) +
									"</span></li>"
								);
							}
							return (
								"<li><span>" +
								escapeHtml(item.routeLabel) +
								"</span>" +
								'<button type="button" class="btn btn--secondary btn--sm" data-resume="' +
								escapeHtml(item.workflowId) +
								'">Resume</button></li>'
							);
						})
						.join("")
				: "<li>No recent trips yet.</li>";
			list.querySelectorAll("[data-resume]").forEach((btn) => {
				btn.addEventListener("click", () =>
					runAction(() => api("/api/travel/" + btn.getAttribute("data-resume")))
				);
			});
		} catch {
			list.innerHTML = "";
		}
	}

	document.addEventListener("DOMContentLoaded", () => {
		loadRecentTrips();

		$("startContinueBtn")?.addEventListener("click", () => {
			const msg = $("tripNotes")?.value?.trim();
			if (!msg) {
				showToast("Describe your flight request first.", true);
				return;
			}
			const startHidden = $("startSection") && !$("startSection").classList.contains("hidden");
			const statusHidden = $("statusSection") && $("statusSection").classList.contains("hidden");
			const body = JSON.stringify({ tripNotes: msg });
			const opts = {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: body,
			};
			if (workflowId && startHidden && statusHidden) {
				runAction(() => api("/api/travel/" + workflowId + "/research", opts));
				return;
			}
			runAction(() => api("/api/travel/start", opts));
		});

		$("newTripBtn")?.addEventListener("click", () => {
			const inProgress = workflowId && isResumableStage(currentStage);
			if (inProgress) {
				if (
					!confirm(
						"Start a new trip? Your current booking is not finished — you can resume it from recent trips."
					)
				) {
					return;
				}
			}
			goToStartSearch();
		});
	});
})();