package de.caydenno1.cxvqoignore;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public class CxvqoIgnoreRegexes {
    private static final String CONFIG_FILE_NAME = "cxvqoignore-regexes.txt";
    private static final String CONFIG_HEADER = "# CxvqoIgnore persistent regex configuration";

    private static final List<String> DEFAULT_RULES = List.of(
        ".*Server is outdated.*",
        ".*The server's mod is outdated.*",
        ".*不向JEI提供配方.*",
        ".*Ignore the JEI/REI/EMI warning above if present.*"
    );

    private static final Object LOCK = new Object();
    private static final List<Pattern> patterns = new ArrayList<>();
    private static volatile boolean loaded = false;

    private static Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
    }

    public static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static void load() {
        synchronized (LOCK) {
            Path configPath = getConfigPath();
            patterns.clear();

            if (Files.notExists(configPath)) {
                CxvqoIgnore.LOGGER.info("Config file not found, creating default rules at {}", configPath);
                for (String rule : DEFAULT_RULES) {
                    compileAndAddUniqueLocked(rule, patterns, new LinkedHashSet<>());
                }
                saveLocked(configPath);
                loaded = true;
                return;
            }

            List<String> lines;
            try {
                lines = Files.readAllLines(configPath, StandardCharsets.UTF_8);
            } catch (IOException e) {
                CxvqoIgnore.LOGGER.error("Failed to read regex config from {}, keeping mod running without crashing", configPath, e);
                loaded = true;
                return;
            }

            Set<String> seen = new LinkedHashSet<>();
            int lineNumber = 0;
            for (String rawLine : lines) {
                lineNumber++;
                String line = rawLine;
                if (lineNumber == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }

                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                if (!seen.add(trimmed)) {
                    CxvqoIgnore.LOGGER.warn("Skipping duplicate regex on line {}: '{}'", lineNumber, trimmed);
                    continue;
                }

                try {
                    patterns.add(Pattern.compile(trimmed, Pattern.CASE_INSENSITIVE));
                } catch (PatternSyntaxException e) {
                    seen.remove(trimmed);
                    CxvqoIgnore.LOGGER.warn(
                        "Skipping invalid regex on line {}: '{}' ({})",
                        lineNumber,
                        trimmed,
                        e.getDescription()
                    );
                }
            }

            loaded = true;
            CxvqoIgnore.LOGGER.info("Loaded {} regex rule(s) from {}", patterns.size(), configPath);
        }
    }

    private static void compileAndAddUniqueLocked(String regex, List<Pattern> target, Set<String> seen) {
        if (seen.add(regex)) {
            target.add(Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
        }
    }

    public static boolean add(String regex) {
        if (regex == null || regex.isEmpty()) {
            throw new PatternSyntaxException("Regex pattern cannot be empty", regex == null ? "" : regex, -1);
        }

        Pattern compiled = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        synchronized (LOCK) {
            ensureLoadedLocked();
            for (Pattern existing : patterns) {
                if (existing.pattern().equals(regex)) {
                    return false;
                }
            }
            patterns.add(compiled);
            saveLocked(getConfigPath());
            return true;
        }
    }

    public static boolean remove(int index) {
        synchronized (LOCK) {
            ensureLoadedLocked();
            if (index < 0 || index >= patterns.size()) {
                return false;
            }
            patterns.remove(index);
            saveLocked(getConfigPath());
            return true;
        }
    }

    public static List<Pattern> getPatterns() {
        synchronized (LOCK) {
            ensureLoadedLocked();
            return Collections.unmodifiableList(new ArrayList<>(patterns));
        }
    }

    public static boolean shouldIgnore(String message) {
        if (message == null) {
            return false;
        }
        List<Pattern> snapshot;
        synchronized (LOCK) {
            ensureLoadedLocked();
            snapshot = new ArrayList<>(patterns);
        }
        for (Pattern pattern : snapshot) {
            if (pattern.matcher(message).matches()) {
                return true;
            }
        }
        return false;
    }

    private static void ensureLoadedLocked() {
        if (!loaded) {
            load();
        }
    }

    private static void saveLocked(Path configPath) {
        Path tempFile = null;
        try {
            Path parent = configPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            List<String> lines = new ArrayList<>(patterns.size() + 2);
            lines.add(CONFIG_HEADER);
            lines.add("");
            for (Pattern pattern : patterns) {
                lines.add(pattern.pattern());
            }

            String content = String.join(System.lineSeparator(), lines) + System.lineSeparator();
            tempFile = Files.createTempFile(parent, "cxvqoignore-regexes-", ".tmp");
            Files.writeString(tempFile, content, StandardCharsets.UTF_8);

            try {
                Files.move(tempFile, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, configPath, StandardCopyOption.REPLACE_EXISTING);
            }
            tempFile = null;
        } catch (IOException e) {
            CxvqoIgnore.LOGGER.error("Failed to save regex config to {}", configPath, e);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // Best-effort cleanup
                }
            }
        }
    }
}
