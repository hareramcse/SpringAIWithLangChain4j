package com.hs.travel_agent.provider.aviationstack;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class AviationStackFlightSearchProviderTest {

	@Test
	void referenceScheduleDateStepsBackToPastYear() {
		LocalDate today = LocalDate.of(2026, 12, 30);
		LocalDate requested = LocalDate.of(2027, 1, 2);
		assertThat(AviationStackFlightSearchProvider.referenceScheduleDate(requested, today))
				.isEqualTo(LocalDate.of(2026, 1, 2));
	}

	@Test
	void detectsPlanRestrictionMessage() {
		assertThat(AviationStackFlightSearchProvider.isRecoverablePlanError(
				new Exception("Access Restricted - Your current Subscription Plan does not support this API Function.")))
				.isTrue();
		assertThat(AviationStackFlightSearchProvider.isRecoverablePlanError(new Exception("Invalid access_key")))
				.isFalse();
	}
}