package net.movingbits.grid;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fault-tolerant parser for logcat files in the format "threadtime" and its relatives:
 * {@code [YYYY-]MM-DD HH:MM:SS.mmm [extra...] PID TID [extra...] L TAG: message}.
 *
 * <p>Every physical line becomes one {@link Entry} - even lines that belong together, such as
 * the lines of a stack trace, so that each of them stays searchable on its own. A line without a
 * recognizable header keeps its whole text in {@link Entry#message}. Header tokens that are
 * neither PID nor TID nor level (a time zone, a UID, ...) are kept as extras instead of being
 * thrown away.</p>
 */
public final class LogcatParser {

    private static final Pattern DATE_TIME = Pattern.compile("^\\s*((?:\\d{2,4}-)?\\d{1,2}-\\d{1,2})\\s+(\\d{1,2}:\\d{2}:\\d{2}(?:[.,]\\d+)?)(?:\\s+(.*))?$");
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final String LEVELS = "VDIWEFA";
    /** Without a limit, a line without level would have its message words taken for header tokens. */
    private static final int MAX_HEADER_TOKENS = 8;

    private LogcatParser() {
        // utility class
    }

    /** One line of a logcat file; fields that are not present are empty, never {@code null}. */
    public static final class Entry {
        public final int line;
        public final String date;
        public final String time;
        public final String pid;
        public final String tid;
        public final String level;
        public final String tag;
        public final String message;
        public final List<String> extras;

        Entry(final int line, final String date, final String time, final String pid, final String tid,
              final String level, final String tag, final String message, final List<String> extras) {
            this.line = line;
            this.date = date;
            this.time = time;
            this.pid = pid;
            this.tid = tid;
            this.level = level;
            this.tag = tag;
            this.message = message;
            this.extras = Collections.unmodifiableList(extras);
        }

        static Entry unparsed(final int line, final String text) {
            return new Entry(line, "", "", "", "", "", "", text, Collections.emptyList());
        }

        /**
         * @param index 0-based
         * @return the extra header token, or an empty string if this line has none at that position
         */
        public String getExtra(final int index) {
            return index >= 0 && index < extras.size() ? extras.get(index) : "";
        }

        /** {@code false} for lines whose text is in {@link #message} only. */
        public boolean hasHeader() {
            return !time.isEmpty();
        }
    }

    /**
     * Reads all lines and hands them over one by one, so that even large files need not be held
     * in memory.
     *
     * @param reader   source; it is not closed
     * @param consumer receives the lines in file order
     * @return number of lines read
     */
    public static int parse(final BufferedReader reader, final Consumer<Entry> consumer) throws IOException {
        int number = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            consumer.accept(parseLine(++number, line));
        }
        return number;
    }

    /**
     * Parses a single line. It never fails: whatever cannot be parsed ends up in the message.
     *
     * @param lineNumber 1-based number of the line within its file
     */
    public static Entry parseLine(final int lineNumber, final String text) {
        final Matcher matcher = DATE_TIME.matcher(text);
        if (!matcher.matches()) {
            return Entry.unparsed(lineNumber, text);
        }
        final String rest = matcher.group(3) == null ? "" : matcher.group(3);

        String pid = "";
        String tid = "";
        final List<String> extras = new ArrayList<>();

        int pos = 0;
        int tokens = 0;
        while (tokens < MAX_HEADER_TOKENS) {
            pos = skipWhitespace(rest, pos);
            if (pos >= rest.length()) {
                break;
            }
            final int end = nextWhitespace(rest, pos);
            final String token = rest.substring(pos, end);
            if (token.length() == 1 && LEVELS.indexOf(token.charAt(0)) >= 0) {
                return withLevel(lineNumber, matcher.group(1), matcher.group(2), pid, tid, token, rest.substring(end), extras);
            }
            final boolean numeric = NUMBER.matcher(token).matches();
            if (numeric && pid.isEmpty()) {
                pid = token;
            } else if (numeric && tid.isEmpty()) {
                tid = token;
            } else {
                extras.add(token);
            }
            pos = end;
            tokens++;
        }
        // Date and time alone are no header: without a level the line is taken as plain text.
        return Entry.unparsed(lineNumber, text);
    }

    private static Entry withLevel(final int lineNumber, final String date, final String time, final String pid, final String tid,
                                   final String level, final String afterLevel, final List<String> extras) {
        // logcat pads the tag with blanks before the colon; the first colon ends it.
        final int colon = afterLevel.indexOf(':');
        final String tag;
        String message;
        if (colon < 0) {
            tag = "";
            message = afterLevel.trim();
        } else {
            tag = afterLevel.substring(0, colon).trim();
            message = afterLevel.substring(colon + 1);
            if (message.startsWith(" ")) {
                message = message.substring(1);
            }
        }
        return new Entry(lineNumber, date, time, pid, tid, level, tag, message, extras);
    }

    private static int skipWhitespace(final String text, final int start) {
        int pos = start;
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
        return pos;
    }

    private static int nextWhitespace(final String text, final int start) {
        int pos = start;
        while (pos < text.length() && !Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
        return pos;
    }
}
