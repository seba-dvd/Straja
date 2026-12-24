package com.straja.intel.domain;

import java.util.List;

/** Weighted average of the providers that gave a score, with each provider's share of the result. */
public record RiskScore(Integer value, List<SourceResult> sources) {

    public static RiskScore of(List<SourceResult> results) {
        int totalWeight = results.stream().filter(SourceResult::counts).mapToInt(SourceResult::weight).sum();
        if (totalWeight == 0) {
            return new RiskScore(null, results);
        }
        double sum = 0;
        for (SourceResult result : results) {
            sum += points(result, totalWeight);
        }
        List<SourceResult> explained = results.stream()
                .map(result -> result.counts()
                        ? result.withContribution(Math.round(points(result, totalWeight) * 10) / 10.0)
                        : result)
                .toList();
        return new RiskScore((int) Math.round(sum), explained);
    }

    private static double points(SourceResult result, int totalWeight) {
        return result.counts() ? (double) result.score() * result.weight() / totalWeight : 0;
    }
}
