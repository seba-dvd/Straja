package com.straja.incident.attack;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.straja.incident.attack.dto.AttackerView;
import com.straja.incident.attack.dto.CountryView;
import com.straja.incident.attack.dto.EventView;
import com.straja.incident.attack.dto.ValueCount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL for attack events and attacker addresses: bulk inserts and aggregates, which JPA does badly.
 * Timestamps travel as UTC LocalDateTime, so the time zone of the JVM never matters.
 */
@Repository
public class AttackStore {

    /** Enough for the largest rule (1,000 events); a flood beyond it changes nothing about the verdict. */
    static final int HISTORY_LIMIT = 5000;
    private static final int PURGE_BATCH = 10_000;

    private static final RowMapper<AttackEvent> EVENT = (row, n) -> new AttackEvent(row.getString("event_key"),
            AttackEventType.valueOf(row.getString("event_type")), row.getString("src_ip"), row.getString("username"),
            row.getString("password"), row.getString("command"), row.getString("session_id"), row.getString("sensor"),
            instant(row, "occurred_at"));

    /** An address that waits for a lookup. */
    public record Pending(String ip, int attempts) {
    }

    public record SourceSummary(long events, Instant lastEventAt) {
    }

    public record Totals(long events, long attackers, long loginsTried, long loginsSucceeded) {
    }

    private final JdbcClient jdbc;
    private final JdbcTemplate template;

    public AttackStore(JdbcClient jdbc, JdbcTemplate template) {
        this.jdbc = jdbc;
        this.template = template;
    }

    /** Stores the events that are new and returns them. */
    public List<AttackEvent> insertNew(AttackSource source, List<AttackEvent> events) {
        int[][] counts = template.batchUpdate("""
                insert ignore into security_events
                    (source, event_key, event_type, src_ip, username, password, command, session_id, sensor, occurred_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, events, events.size(), (PreparedStatement row, AttackEvent event) -> {
            row.setString(1, source.name());
            row.setString(2, event.key());
            row.setString(3, event.type().name());
            row.setString(4, event.srcIp());
            row.setString(5, event.username());
            row.setString(6, event.password());
            row.setString(7, event.command());
            row.setString(8, event.sessionId());
            row.setString(9, event.sensor());
            row.setObject(10, utc(event.occurredAt()));
        });
        List<AttackEvent> stored = new ArrayList<>();
        for (int i = 0; i < events.size(); i++) {
            // The driver may answer "it worked, count unknown"; then the event is treated as new.
            if (counts[0][i] > 0 || counts[0][i] == Statement.SUCCESS_NO_INFO) {
                stored.add(events.get(i));
            }
        }
        return stored;
    }

    /** One attacker's events between two moments, oldest first. */
    public List<AttackEvent> history(AttackSource source, String ip, Instant from, Instant to) {
        List<AttackEvent> newestFirst = new ArrayList<>(jdbc.sql("""
                        select * from security_events
                        where source = :source and src_ip = :ip and occurred_at between :from and :to
                        order by occurred_at desc, id desc limit :limit
                        """)
                .param("source", source.name()).param("ip", ip).param("from", utc(from)).param("to", utc(to))
                .param("limit", HISTORY_LIMIT)
                .query(EVENT).list());
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    /** Remembers an address and queues a lookup when it is new, or when what is known about it is older than {@code stale}. */
    public void noticeAttacker(AttackSource source, String ip, Instant now, Instant stale) {
        // MySQL applies the assignments from left to right, so attempts and next_attempt_at must come before status.
        jdbc.sql("""
                        insert into attacker_ips (source, ip, status, next_attempt_at)
                        values (:source, :ip, 'PENDING', :now)
                        on duplicate key update
                            attempts = if(status = 'DONE' and checked_at < :stale, 0, attempts),
                            next_attempt_at = if(status = 'DONE' and checked_at < :stale, :now, next_attempt_at),
                            status = if(status = 'DONE' and checked_at < :stale, 'PENDING', status)
                        """)
                .param("source", source.name()).param("ip", ip).param("now", utc(now)).param("stale", utc(stale))
                .update();
    }

    public List<Pending> dueForLookup(Instant now, int limit) {
        return jdbc.sql("""
                        select ip, attempts from attacker_ips
                        where source = 'HONEYPOT' and status = 'PENDING' and next_attempt_at <= :now
                        order by next_attempt_at limit :limit
                        """)
                .param("now", utc(now)).param("limit", limit)
                .query((row, n) -> new Pending(row.getString("ip"), row.getInt("attempts"))).list();
    }

    public void saveProfile(AttackSource source, AttackerProfile profile, Instant now) {
        jdbc.sql("""
                        update attacker_ips set status = 'DONE', country_code = :country, asn = :asn,
                            network_owner = :owner, risk_score = :risk, checked_at = :now
                        where source = :source and ip = :ip
                        """)
                .param("country", profile.countryCode()).param("asn", profile.asn())
                .param("owner", profile.networkOwner()).param("risk", profile.riskScore())
                .param("now", utc(now)).param("source", source.name()).param("ip", profile.ip())
                .update();
    }

    public void postponeLookup(String ip, Instant nextAttempt) {
        jdbc.sql("""
                        update attacker_ips set attempts = attempts + 1, next_attempt_at = :next
                        where source = 'HONEYPOT' and ip = :ip
                        """)
                .param("next", utc(nextAttempt)).param("ip", ip).update();
    }

    public SourceSummary summary(AttackSource source) {
        return jdbc.sql("select count(*) as events, max(occurred_at) as latest from security_events where source = :source")
                .param("source", source.name())
                .query((row, n) -> new SourceSummary(row.getLong("events"), instant(row, "latest"))).single();
    }

    public Totals totals(AttackSource source, Instant from) {
        return jdbc.sql("""
                        select count(*) as events, count(distinct src_ip) as attackers,
                               coalesce(sum(event_type in ('LOGIN_FAILED', 'LOGIN_SUCCEEDED')), 0) as tried,
                               coalesce(sum(event_type = 'LOGIN_SUCCEEDED'), 0) as succeeded
                        from security_events where source = :source and occurred_at >= :from
                        """)
                .param("source", source.name()).param("from", utc(from))
                .query((row, n) -> new Totals(row.getLong("events"), row.getLong("attackers"), row.getLong("tried"),
                        row.getLong("succeeded"))).single();
    }

    /** Events per time bucket, counted from {@code from}. */
    public long[] timeline(AttackSource source, Instant from, long bucketSeconds, int buckets) {
        long[] counts = new long[buckets];
        jdbc.sql("""
                        select timestampdiff(second, :from, occurred_at) div :bucket as slot, count(*) as events
                        from security_events where source = :source and occurred_at >= :from group by slot
                        """)
                .param("source", source.name()).param("from", utc(from)).param("bucket", bucketSeconds)
                .query(row -> {
                    counts[(int) Math.min(row.getLong("slot"), buckets - 1L)] += row.getLong("events");
                });
        return counts;
    }

    public List<AttackerView> topAttackers(AttackSource source, Instant from, int limit) {
        return jdbc.sql("""
                        select e.src_ip, count(*) as events, max(e.occurred_at) as latest,
                               a.country_code, a.network_owner, a.risk_score
                        from security_events e
                        left join attacker_ips a on a.source = e.source and a.ip = e.src_ip
                        where e.source = :source and e.occurred_at >= :from
                        group by e.src_ip, a.country_code, a.network_owner, a.risk_score
                        order by events desc, latest desc limit :limit
                        """)
                .param("source", source.name()).param("from", utc(from)).param("limit", limit)
                .query((row, n) -> new AttackerView(row.getString("src_ip"), row.getString("country_code"),
                        row.getString("network_owner"), row.getObject("risk_score", Integer.class),
                        row.getLong("events"), instant(row, "latest"))).list();
    }

    public List<CountryView> topCountries(AttackSource source, Instant from, int limit) {
        return jdbc.sql("""
                        select a.country_code, count(distinct e.src_ip) as attackers, count(*) as events
                        from security_events e
                        join attacker_ips a on a.source = e.source and a.ip = e.src_ip
                        where e.source = :source and e.occurred_at >= :from and a.country_code is not null
                        group by a.country_code order by attackers desc, events desc limit :limit
                        """)
                .param("source", source.name()).param("from", utc(from)).param("limit", limit)
                .query((row, n) -> new CountryView(row.getString("country_code"), row.getLong("attackers"),
                        row.getLong("events"))).list();
    }

    /** The columns whose most common values are shown. An enum, so no text from outside ever reaches the SQL. */
    public enum Column {
        USERNAME("username", "('LOGIN_FAILED', 'LOGIN_SUCCEEDED')"),
        PASSWORD("password", "('LOGIN_FAILED', 'LOGIN_SUCCEEDED')"),
        COMMAND("left(command, 255)", "('COMMAND')");

        private final String expression;
        private final String events;

        Column(String expression, String events) {
            this.expression = expression;
            this.events = events;
        }
    }

    public List<ValueCount> topValues(AttackSource source, Column column, Instant from, int limit) {
        // Compared byte by byte: "Admin" and "admin" are different guesses.
        return jdbc.sql("""
                        select min(%1$s) as value, count(*) as times from security_events
                        where source = :source and occurred_at >= :from and event_type in %2$s and %1$s is not null
                        group by binary %1$s order by times desc, value limit :limit
                        """.formatted(column.expression, column.events))
                .param("source", source.name()).param("from", utc(from)).param("limit", limit)
                .query((row, n) -> new ValueCount(row.getString("value"), row.getLong("times"))).list();
    }

    public Page<EventView> events(AttackSource source, String ip, Pageable pageable) {
        String where = " from security_events where source = :source and (:ip is null or src_ip = :ip)";
        List<EventView> content = jdbc.sql("select *" + where + " order by occurred_at desc, id desc limit :limit offset :offset")
                .param("source", source.name()).param("ip", ip)
                .param("limit", pageable.getPageSize()).param("offset", pageable.getOffset())
                .query((row, n) -> new EventView(row.getLong("id"), AttackEventType.valueOf(row.getString("event_type")),
                        row.getString("src_ip"), row.getString("username"), row.getString("password"),
                        row.getString("command"), row.getString("session_id"), instant(row, "occurred_at"))).list();
        long total = jdbc.sql("select count(*)" + where).param("source", source.name()).param("ip", ip)
                .query(Long.class).single();
        return new PageImpl<>(content, pageable, total);
    }

    /** Deletes in small steps, so a big clean-up never blocks new events for long. */
    public int purgeOlderThan(Instant cutoff) {
        int total = 0;
        int deleted;
        do {
            deleted = jdbc.sql("delete from security_events where occurred_at < :cutoff limit :batch")
                    .param("cutoff", utc(cutoff)).param("batch", PURGE_BATCH).update();
            total += deleted;
        } while (deleted == PURGE_BATCH);
        jdbc.sql("""
                        delete from attacker_ips where next_attempt_at < :cutoff and not exists
                            (select 1 from security_events e where e.source = attacker_ips.source and e.src_ip = attacker_ips.ip)
                        """)
                .param("cutoff", utc(cutoff)).update();
        return total;
    }

    public void deletePractice() {
        jdbc.sql("delete from security_events where source = 'SIMULATION'").update();
        jdbc.sql("delete from attacker_ips where source = 'SIMULATION'").update();
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        LocalDateTime value = row.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
