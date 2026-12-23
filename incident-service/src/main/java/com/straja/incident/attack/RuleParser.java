package com.straja.incident.attack;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import com.straja.incident.domain.Severity;
import org.springframework.boot.convert.DurationStyle;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/** Reads one rule file. Strict: a misspelled field is an error, never a rule that silently does something else. */
final class RuleParser {

    static final Duration MAX_WINDOW = Duration.ofHours(24);
    static final int MAX_COUNT = 1000;

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{1,40}");
    private static final Pattern MITRE = Pattern.compile("T\\d{4}(\\.\\d{3})?");
    private static final Set<String> FIELDS =
            Set.of("id", "title", "description", "mitre", "severity", "notify", "when");
    private static final Set<String> EVENT_FIELDS = Set.of("event", "count", "within", "distinct", "command_contains");
    private static final Set<String> REPUTATION_FIELDS = Set.of("risk_at_least");

    private RuleParser() {
    }

    static Rule parse(String yaml) {
        Object document;
        try {
            document = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            throw new IllegalArgumentException("is not valid YAML: " + e.getMessage(), e);
        }
        Map<?, ?> root = map(document, "the file");
        only(root, FIELDS);
        Map<?, ?> when = map(root.get("when"), "when");
        boolean reputation = when.containsKey("risk_at_least");
        only(when, reputation ? REPUTATION_FIELDS : EVENT_FIELDS);

        String id = pattern(root, "id", ID);
        String title = text(root, "title", 100);
        String description = text(root, "description", 500);
        String mitre = pattern(root, "mitre", MITRE);
        Severity severity = enumValue(Severity.class, root, "severity");
        boolean notify = bool(root, "notify");
        if (reputation) {
            return new Rule(id, title, description, mitre, severity, notify, null, 1, Duration.ZERO, null, List.of(),
                    integer(when, "risk_at_least", 1, 100));
        }
        int count = when.containsKey("count") ? integer(when, "count", 1, MAX_COUNT) : 1;
        if (count > 1 && !when.containsKey("within")) {
            throw new IllegalArgumentException("needs 'within' because 'count' is more than 1");
        }
        Rule.Field distinct = when.containsKey("distinct") ? enumValue(Rule.Field.class, when, "distinct") : null;
        return new Rule(id, title, description, mitre, severity, notify, enumValue(AttackEventType.class, when, "event"),
                count, window(when), distinct, texts(when, "command_contains"), null);
    }

    private static Duration window(Map<?, ?> when) {
        if (!when.containsKey("within")) {
            return Duration.ZERO;
        }
        Duration window;
        try {
            window = DurationStyle.SIMPLE.parse(String.valueOf(when.get("within")));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'within' must look like 30s, 5m or 2h", e);
        }
        if (window.isNegative() || window.isZero() || window.compareTo(MAX_WINDOW) > 0) {
            throw new IllegalArgumentException("'within' must be more than 0 and at most 24h");
        }
        return window;
    }

    private static Map<?, ?> map(Object value, String name) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IllegalArgumentException(name + " must be a list of 'name: value' lines");
    }

    private static void only(Map<?, ?> map, Set<String> allowed) {
        for (Object key : map.keySet()) {
            if (!(key instanceof String name) || !allowed.contains(name)) {
                throw new IllegalArgumentException("has an unknown field '" + key + "'; allowed: " + new TreeSet<>(allowed));
            }
        }
    }

    private static String text(Map<?, ?> map, String name, int max) {
        if (map.get(name) instanceof String value && !value.isBlank() && value.strip().length() <= max) {
            return value.strip();
        }
        throw new IllegalArgumentException("'" + name + "' must be a text of 1 to " + max + " characters");
    }

    private static String pattern(Map<?, ?> map, String name, Pattern pattern) {
        if (map.get(name) instanceof String value && pattern.matcher(value).matches()) {
            return value;
        }
        throw new IllegalArgumentException("'" + name + "' must match " + pattern);
    }

    private static boolean bool(Map<?, ?> map, String name) {
        if (map.get(name) instanceof Boolean value) {
            return value;
        }
        throw new IllegalArgumentException("'" + name + "' must be true or false");
    }

    private static int integer(Map<?, ?> map, String name, int min, int max) {
        if (map.get(name) instanceof Integer value && value >= min && value <= max) {
            return value;
        }
        throw new IllegalArgumentException("'" + name + "' must be a whole number from " + min + " to " + max);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, Map<?, ?> map, String name) {
        try {
            return Enum.valueOf(type, String.valueOf(map.get(name)).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'" + name + "' must be one of "
                    + List.of(type.getEnumConstants()).toString().toLowerCase(Locale.ROOT), e);
        }
    }

    private static List<String> texts(Map<?, ?> map, String name) {
        if (!map.containsKey(name)) {
            return List.of();
        }
        if (map.get(name) instanceof List<?> values && !values.isEmpty()
                && values.stream().allMatch(value -> value instanceof String text && !text.isBlank())) {
            return values.stream().map(value -> ((String) value).toLowerCase(Locale.ROOT)).toList();
        }
        throw new IllegalArgumentException("'" + name + "' must be a list of texts");
    }
}
