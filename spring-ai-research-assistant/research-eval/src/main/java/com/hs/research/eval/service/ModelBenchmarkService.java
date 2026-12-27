package com.hs.research.eval.service;

import java.util.List;

public interface ModelBenchmarkService {

	BenchmarkReport runBenchmark(int maxQueries);

	record BenchmarkEntry(
			String query,
			double scorePowerful, long latencyPowerful,
			double scoreFast, long latencyFast
	) {}

	record BenchmarkReport(
			String modelA, String modelB, int totalQueries,
			double avgScoreA, double avgScoreB,
			long avgLatencyA, long avgLatencyB,
			double qualityGap,
			List<BenchmarkEntry> entries
	) {}
}