package com.straja.incident.attack.dto;

import java.time.Instant;
import java.util.List;

public record AttackSummaryResponse(
        Instant from,
        Instant to,
        long events,
        long attackers,
        long loginsTried,
        long loginsSucceeded,
        long bucketSeconds,
        List<Point> timeline,
        List<AttackerView> topAttackers,
        List<CountryView> topCountries,
        List<ValueCount> topUsernames,
        List<ValueCount> topPasswords,
        List<ValueCount> topCommands) {

    public record Point(Instant at, long events) {
    }
}
