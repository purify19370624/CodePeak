package com.codeleap.judge;

import java.util.regex.Pattern;

/** 判题前为函数式提交自动补充依赖和标准输入输出入口。 */
public final class JudgeCodePreparer {

    private static final Pattern CPP_MAIN = Pattern.compile("\\b(?:int|void)\\s+main\\s*\\(");
    private static final Pattern JAVA_MAIN = Pattern.compile("\\bstatic\\s+void\\s+main\\s*\\(");
    private static final Pattern PYTHON_MAIN = Pattern.compile("(?m)^\\s*(?:def\\s+main\\s*\\(|if\\s+__name__\\s*==)");
    private static final Pattern RUST_MAIN = Pattern.compile("\\bfn\\s+main\\s*\\(");
    private static final Pattern JAVASCRIPT_IO = Pattern.compile("(?:process\\.stdin|readFileSync\\s*\\(\\s*[01]\\s*,)");

    private JudgeCodePreparer() {
    }

    public static String prepare(JudgeLanguage language, String submittedCode, String completeTemplate) {
        String code = submittedCode == null ? "" : submittedCode;
        if (code.contains(language.harnessMarker()) || hasEntrypoint(language, code)) {
            return code;
        }
        if (completeTemplate == null || completeTemplate.isBlank()) {
            return code;
        }
        String marker = language.harnessMarker();
        int markerIndex = completeTemplate.indexOf(marker);
        if (markerIndex < 0) {
            return code;
        }
        String harness = completeTemplate.substring(markerIndex + marker.length());
        String prepared = code.strip();
        String preamble = preamble(completeTemplate, language);
        if (!preamble.isBlank() && !hasRequiredPreamble(language, prepared)) {
            prepared = preamble.strip() + "\n\n" + prepared;
        }
        return prepared.stripTrailing() + "\n\n" + marker + "\n" + harness.stripLeading();
    }

    public static boolean hasEntrypoint(JudgeLanguage language, String code) {
        if (code != null && code.contains(language.harnessMarker())) {
            return true;
        }
        String source = stripComments(language, code == null ? "" : code);
        return switch (language) {
            case CPP -> CPP_MAIN.matcher(source).find();
            case JAVA -> JAVA_MAIN.matcher(source).find();
            case PYTHON -> PYTHON_MAIN.matcher(source).find();
            case RUST -> RUST_MAIN.matcher(source).find();
            case JAVASCRIPT -> JAVASCRIPT_IO.matcher(source).find();
        };
    }

    private static String stripComments(JudgeLanguage language, String source) {
        String withoutBlock = source.replaceAll("(?s)/\\*.*?\\*/", "");
        if (language == JudgeLanguage.PYTHON) {
            return withoutBlock.replaceAll("(?m)#.*$", "");
        }
        return withoutBlock.replaceAll("(?m)//.*$", "");
    }

    private static String preamble(String completeTemplate, JudgeLanguage language) {
        String declaration = switch (language) {
            case CPP, JAVA, PYTHON -> "class Solution";
            case RUST -> "impl Solution";
            case JAVASCRIPT -> "var ";
        };
        int index = completeTemplate.indexOf(declaration);
        return index <= 0 ? "" : completeTemplate.substring(0, index);
    }

    private static boolean hasRequiredPreamble(JudgeLanguage language, String code) {
        return switch (language) {
            case CPP -> code.contains("#include");
            case JAVA -> code.contains("import java.");
            case PYTHON -> code.contains("from typing import") || code.contains("import ");
            case RUST -> code.contains("struct Solution");
            case JAVASCRIPT -> true;
        };
    }
}
