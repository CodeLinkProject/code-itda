package com.codeitda.mycode;

import com.codeitda.github.SourceSafety;
import java.util.regex.Pattern;

final class ExternalSafety {
    private static final Pattern PERSONAL = Pattern.compile(
        "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b|(?<!\\d)(?:\\+?82[- .]?)?01[016789][- .]?\\d{3,4}[- .]?\\d{4}(?!\\d)");
    private ExternalSafety() {}
    static boolean rejected(String text) {
        return SourceSafety.hasSecret(text) || PERSONAL.matcher(text).find();
    }
}
