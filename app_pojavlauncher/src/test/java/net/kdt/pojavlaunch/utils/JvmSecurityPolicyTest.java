package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class JvmSecurityPolicyTest {
    @Test public void mitigatesX8664WithoutChangingGameArguments() {
        List<String> options = Arrays.asList("-XX:+UseBASE64Intrinsics", "-Xmx1G", "example.Main",
                "-XX:+UseBASE64Intrinsics");
        assertEquals(Arrays.asList("-XX:-UseBASE64Intrinsics", "-Xmx1G", "example.Main",
                "-XX:+UseBASE64Intrinsics"), JvmSecurityPolicy.harden(options, true, 25));
        assertSame(options, JvmSecurityPolicy.harden(options, false, 25));
        assertSame(options, JvmSecurityPolicy.harden(options, true, 8));
    }
}
