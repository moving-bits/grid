package com.movingbits.grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class LogcatParserTest {

    @Test
    public void threadtimeLineIsSplitIntoItsFields() {
        final LogcatParser.Entry e = LogcatParser.parseLine(7, "11-28 10:15:30.123  1234  5678 I cgeo    : Hello: world");
        assertEquals(7, e.line);
        assertEquals("11-28", e.date);
        assertEquals("10:15:30.123", e.time);
        assertEquals("1234", e.pid);
        assertEquals("5678", e.tid);
        assertEquals("I", e.level);
        assertEquals("cgeo", e.tag);
        assertEquals("Hello: world", e.message);
        assertEquals(Collections.emptyList(), e.extras);
        assertTrue(e.hasHeader());
    }

    @Test
    public void yearAndUnknownHeaderFieldsAreKept() {
        final LogcatParser.Entry e = LogcatParser.parseLine(1, "2026-11-28 10:15:30.123456 +0100 u0_a123 1234 5678 E AndroidRuntime: FATAL EXCEPTION: main");
        assertEquals("2026-11-28", e.date);
        assertEquals("10:15:30.123456", e.time);
        assertEquals(Arrays.asList("+0100", "u0_a123"), e.extras);
        assertEquals("u0_a123", e.getExtra(1));
        assertEquals("", e.getExtra(2));
        assertEquals("1234", e.pid);
        assertEquals("5678", e.tid);
        assertEquals("E", e.level);
        assertEquals("AndroidRuntime", e.tag);
        assertEquals("FATAL EXCEPTION: main", e.message);
    }

    @Test
    public void aThirdNumberBecomesAnExtra() {
        final LogcatParser.Entry e = LogcatParser.parseLine(1, "11-28 10:15:30.123 1000 1234 5678 D tag: msg");
        assertEquals("1000", e.pid);
        assertEquals("1234", e.tid);
        assertEquals(Collections.singletonList("5678"), e.extras);
    }

    @Test
    public void emptyMessageAndMissingColon() {
        assertEquals("", LogcatParser.parseLine(1, "11-28 10:15:30.123 1 2 W tag:").message);
        final LogcatParser.Entry e = LogcatParser.parseLine(1, "11-28 10:15:30.123 1 2 W something without colon");
        assertEquals("", e.tag);
        assertEquals("something without colon", e.message);
    }

    @Test
    public void linesWithoutHeaderKeepTheirTextAsMessage() {
        final LogcatParser.Entry e = LogcatParser.parseLine(3, "--------- beginning of main");
        assertFalse(e.hasHeader());
        assertEquals("--------- beginning of main", e.message);
        assertEquals("", e.date);
        assertEquals("", e.pid);
        assertEquals("", e.level);
        assertEquals("", e.tag);
        // date and time, but no level
        assertFalse(LogcatParser.parseLine(1, "11-28 10:15:30.123 just some text here").hasHeader());
        assertEquals("", LogcatParser.parseLine(1, "").message);
    }

    @Test
    public void everyLineOfAFileBecomesAnEntry() throws IOException {
        final String text = "--------- beginning of main\n11-28 10:15:30.123 1 2 I a: one\r\n\tat some.Stack(Trace.java:1)\n11-28 10:15:30.124 x 1 2 I a: two";
        final List<LogcatParser.Entry> entries = new ArrayList<>();
        final int lines = LogcatParser.parse(new BufferedReader(new StringReader(text)), entries::add);
        assertEquals(4, lines);
        assertEquals(4, entries.size());
        assertFalse(entries.get(0).hasHeader());
        assertEquals("one", entries.get(1).message);
        assertEquals("\tat some.Stack(Trace.java:1)", entries.get(2).message);
        assertEquals(4, entries.get(3).line);
        assertEquals(Collections.singletonList("x"), entries.get(3).extras);
    }
}
