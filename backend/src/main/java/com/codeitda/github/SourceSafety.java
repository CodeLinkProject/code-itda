package com.codeitda.github;

import java.util.regex.Pattern;

public final class SourceSafety {
    private static final Pattern SECRET = Pattern.compile(
        "(?i)\\b[\\w-]*(?:api[_-]?key|secret|password|passwd|token|credential|private[_-]?key)[\\w-]*[\"']?\\s*[:=]\\s*[\"'\\x60][^\"'\\r\\n\\x60]{6,}[\"'\\x60]"
        + "|-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----|\\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|(?:AKIA|ASIA)[0-9A-Z]{16}|sk-[A-Za-z0-9_-]{20,}|xox[baprs]-[A-Za-z0-9-]{10,})"
        + "|\\b(?:postgres(?:ql)?|mysql|mongodb(?:\\+srv)?|redis|https?)://[^\\s:/]+:[^\\s@/]+@"
        + "|\\bBearer\\s+[A-Za-z0-9._~-]{20,}");

    private SourceSafety() {}
    public static boolean hasSecret(String text) { return SECRET.matcher(text).find(); }
}
