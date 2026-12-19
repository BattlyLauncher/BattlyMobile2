package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import static org.junit.Assert.*;

public class MclogsUploaderTest {
    @Test public void keepsCrashAndRedactsAfterLargeLogWithoutExceedingLineLimit() {
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 25000; i++) log.append("info ").append(i).append("\r\n");
        log.append("fatal: --accessToken dummyValue");
        String result = MclogsUploader.redactAndLimit(log.toString());
        assertEquals(25000, result.split("\\n", -1).length);
        assertTrue(result.startsWith("[Battly: earlier log lines were truncated]\ninfo 2\r\n"));
        assertTrue(result.endsWith("fatal: --accessToken [REDACTED]"));
        assertFalse(result.contains("dummyValue"));
    }

    @Test public void leavesSmallLogIntact() {
        assertEquals("a\nb\n", MclogsUploader.redactAndLimit("a\nb\n"));
    }
}
