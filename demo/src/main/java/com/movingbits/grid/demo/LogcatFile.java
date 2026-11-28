package com.movingbits.grid.demo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a logcat output in "threadtime" format, as written by {@code adb logcat -v threadtime}:
 *
 * <pre>
 * 11-28 09:12:03.104  1203  1203 I ActivityManager: Start proc 4711:com.example.notes/...
 * </pre>
 */
final class LogcatFile {

    /** Name of the dummy log within the demo's assets. */
    static final String DEMO_ASSET = "demo_logcat.txt";

    // The tag may contain blanks and colons of its own; only ": " after it ends it.
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{2}-\\d{2})\\s+(\\d{2}:\\d{2}:\\d{2}\\.\\d{3})\\s+(\\d+)\\s+(\\d+)\\s+([VDIWEF])\\s+(.*?)\\s*: (.*)$");

    private LogcatFile() {
        // utility class
    }

    /**
     * Parses a whole log. Lines that do not follow the format - an older logcat may break a
     * message across lines - are appended to the message before them instead of being lost.
     */
    static List<LogEntry> read(final InputStream input) throws IOException {
        final List<LogEntry> entries = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("---------")) {
                    // blank lines and the "beginning of main" markers carry no entry
                    continue;
                }
                final Matcher match = LINE.matcher(line);
                if (match.matches()) {
                    entries.add(new LogEntry(match.group(1), match.group(2),
                            Integer.valueOf(match.group(3)), Integer.valueOf(match.group(4)),
                            match.group(5).charAt(0), match.group(6), match.group(7)));
                } else if (!entries.isEmpty()) {
                    final LogEntry last = entries.remove(entries.size() - 1);
                    entries.add(new LogEntry(last.date(), last.time(), last.pid(), last.tid(),
                            last.level(), last.tag(), last.message() + "\n" + line));
                }
            }
        }
        return entries;
    }
}
