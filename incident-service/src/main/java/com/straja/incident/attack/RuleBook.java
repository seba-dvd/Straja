package com.straja.incident.attack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The rules in use. The folder is read again every 30 seconds, so a rule can be changed without a restart.
 * If any file is wrong the last good set stays in use and the problem is shown in the dashboard:
 * a typo must not switch detection off.
 */
@Component
public class RuleBook {

    private static final Logger log = LoggerFactory.getLogger(RuleBook.class);

    /** @param problem why the files on disk are not in use, or null */
    public record Loaded(List<Rule> rules, String problem) {
    }

    private final Path directory;
    private Map<String, String> lastSeen;
    private volatile Loaded loaded = new Loaded(List.of(), null);

    public RuleBook(AttackProperties properties) {
        this.directory = properties.rulesDir();
        reload();
    }

    public Loaded current() {
        return loaded;
    }

    @Scheduled(fixedDelayString = "PT30S", initialDelayString = "PT30S")
    public final synchronized void reload() {
        Map<String, String> files;
        try {
            files = read();
        } catch (IOException e) {
            // Forgotten on purpose: the same files must be loaded again once they are readable.
            lastSeen = null;
            fail("The rules folder cannot be read (" + e.getClass().getSimpleName() + ")");
            return;
        }
        if (files.equals(lastSeen)) {
            return;
        }
        lastSeen = files;
        if (files.isEmpty()) {
            fail("The rules folder has no .yml files");
            return;
        }
        Map<String, Rule> rules = new LinkedHashMap<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            try {
                Rule rule = RuleParser.parse(file.getValue());
                if (rules.putIfAbsent(rule.id(), rule) != null) {
                    throw new IllegalArgumentException("uses the id '" + rule.id() + "', which another file has");
                }
            } catch (IllegalArgumentException e) {
                fail(file.getKey() + " " + e.getMessage());
                return;
            }
        }
        loaded = new Loaded(List.copyOf(rules.values()), null);
        log.info("Loaded {} detection rules: {}", rules.size(), rules.keySet());
    }

    private void fail(String problem) {
        if (!problem.equals(loaded.problem())) {
            log.error("Detection rules not updated, {} stay in use. {}", loaded.rules().size(), problem);
        }
        loaded = new Loaded(loaded.rules(), problem);
    }

    private Map<String, String> read() throws IOException {
        List<Path> paths;
        try (Stream<Path> entries = Files.list(directory)) {
            paths = entries.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
        Map<String, String> files = new LinkedHashMap<>();
        for (Path path : new ArrayList<>(paths)) {
            files.put(path.getFileName().toString(), Files.readString(path));
        }
        return files;
    }
}
