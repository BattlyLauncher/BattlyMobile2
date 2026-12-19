package net.kdt.pojavlaunch.utils;

import java.util.ArrayList;
import java.util.List;

final class JvmSecurityPolicy {
    private JvmSecurityPolicy() {}

    static List<String> harden(List<String> arguments, boolean x86_64, int javaMajor) {
        if (!x86_64 || javaMajor < 17) return arguments;
        // CVE-2026-114938 only affects the accelerated x86-64 decoder.
        return JvmArgumentMerger.withLeadingJvmOption(arguments, "-XX:-UseBASE64Intrinsics");
    }

    static void apply(ArrayList<String> arguments, boolean x86_64, int javaMajor) {
        List<String> hardened = harden(arguments, x86_64, javaMajor);
        if (hardened == arguments) return;
        arguments.clear();
        arguments.addAll(hardened);
    }
}
