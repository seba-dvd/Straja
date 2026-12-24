package com.straja.incident.attack.dto;

import java.time.Instant;
import java.util.List;

import com.straja.incident.attack.Rule;
import com.straja.incident.domain.Severity;
import io.swagger.v3.oas.annotations.media.Schema;

public record AttackStatusResponse(
        @Schema(description = "Whether Straja accepts events from a honeypot") boolean honeypotEnabled,
        long honeypotEvents,
        @Schema(nullable = true) Instant lastHoneypotEventAt,
        long practiceEvents,
        @Schema(description = "Whether attacking addresses are looked up at intel-service") boolean lookupsEnabled,
        List<RuleView> rules,
        @Schema(description = "Why the rule files on disk are not in use", nullable = true) String rulesProblem) {

    public record RuleView(String id, String title, String description, String mitre, Severity severity, boolean sendsMessage) {

        public static RuleView from(Rule rule) {
            return new RuleView(rule.id(), rule.title(), rule.description(), rule.mitre(), rule.severity(), rule.sendsMessage());
        }
    }
}
