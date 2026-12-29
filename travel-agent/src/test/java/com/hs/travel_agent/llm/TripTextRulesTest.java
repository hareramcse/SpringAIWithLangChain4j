package com.hs.travel_agent.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.hs.travel_agent.domain.TravelClass;

class TripTextRulesTest {

	@Test
	void parsesExampleFlightSentence() {
		var r = TripTextRules.parse(
				"book a flight for 2 adults from Bangalore to Delhi in business class on 2nd january 2027. "
						+ "flight should be non stop and under 20 thousand",
				LocalDate.of(2026, 12, 1));
		assertThat(r.sourceCity()).isEqualTo("Bengaluru");
		assertThat(r.destinationCity()).isEqualTo("Delhi");
		assertThat(r.passengers()).isEqualTo(2);
		assertThat(r.travelClass()).isEqualTo(TravelClass.BUSINESS);
		assertThat(r.departureDate()).isEqualTo(LocalDate.of(2027, 1, 2));
		assertThat(r.maxStops()).isZero();
		assertThat(r.maxBudgetInr()).isEqualTo(20_000);
		assertThat(r.returnDate()).isNull();
	}

	@Test
	void parsesBudgetWithRupeeSymbol() {
		var r = TripTextRules.parse(
				"Book a flight for 2 adults from Bangalore to Delhi in business class on 2 January 2027. "
						+ "Non-stop and under ₹40,000.",
				LocalDate.of(2026, 12, 1));
		assertThat(r.maxBudgetInr()).isEqualTo(40_000);
		assertThat(r.maxStops()).isZero();
	}

	@Test
	void parseBudgetUnderstandsThousand() {
		assertThat(TripTextRules.parseBudget("under 20 thousand")).isEqualTo(20_000);
	}
}