package com.straja.incident.attack;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * One thing an attacker did.
 *
 * @param key     unique per source; chosen by the sender so that a resent event is recognised
 * @param command the command typed, or the URL for a FILE_DOWNLOAD
 */
public record AttackEvent(String key, AttackEventType type, String srcIp, String username, String password,
                          String command, String sessionId, String sensor, Instant occurredAt) {

    static final int MAX_CREDENTIAL = 255;
    static final int MAX_COMMAND = 4000;

    public AttackEvent {
        srcIp = SourceIp.normalize(srcIp);
        // Attackers choose these texts. Cutting them keeps one absurd value from blocking a whole batch.
        username = cut(username, MAX_CREDENTIAL);
        password = cut(password, MAX_CREDENTIAL);
        command = cut(command, MAX_COMMAND);
        occurredAt = occurredAt.truncatedTo(ChronoUnit.MICROS);
    }

    AttackEvent at(Instant moment) {
        return new AttackEvent(key, type, srcIp, username, password, command, sessionId, sensor, moment);
    }

    private static String cut(String text, int max) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        if (text.length() <= max) {
            return text;
        }
        // Never cut an emoji (surrogate pair) in half: MySQL would refuse the text.
        return text.substring(0, Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max);
    }
}
