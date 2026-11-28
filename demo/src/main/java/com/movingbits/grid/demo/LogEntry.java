package com.movingbits.grid.demo;

import java.util.Comparator;

/**
 * demo data: one entry of a logcat output in "threadtime" format
 */
public record LogEntry(String date, String time, Integer pid, Integer tid, char level, String tag, String message) {

    /** Severity from verbose to fatal; sorting by level follows it rather than the alphabet. */
    private static final String LEVELS = "VDIWEF";

    /** Orders entries by their severity, the most verbose first. */
    public static final Comparator<LogEntry> BY_SEVERITY = Comparator.comparingInt(LogEntry::severity);

    /**
     * Orders entries by date and time. Both are zero-padded, so comparing them as text is
     * enough - and keeps the original order for entries of the same millisecond.
     */
    public static final Comparator<LogEntry> BY_TIMESTAMP = Comparator.comparing(LogEntry::date).thenComparing(LogEntry::time);

    public String getPidAsString() {
        return String.valueOf(pid);
    }

    public String getTidAsString() {
        return String.valueOf(tid);
    }

    public String getLevelAsString() {
        return String.valueOf(level);
    }

    /** Position of the level within {@link #LEVELS}; unknown levels sort last. */
    private int severity() {
        final int index = LEVELS.indexOf(level);
        return index < 0 ? LEVELS.length() : index;
    }
}
