package com.straja.intel.domain;

/**
 * What one provider said, and how much it moved the final score.
 *
 * @param score        the provider's own 0-100 score; null when it gave none
 * @param weight       the configured relative weight; 0 for providers that never score
 * @param contribution points this provider added to the final score; null when it did not count
 * @param detail       one sentence for people: the evidence, or why there is none
 */
public record SourceResult(IntelSource source, SourceStatus status, Integer score, int weight,
                           Double contribution, String detail) {

    public SourceResult withContribution(Double points) {
        return new SourceResult(source, status, score, weight, points, detail);
    }

    boolean counts() {
        return score != null && weight > 0;
    }
}
