package com.codeleap.judge;

import java.util.regex.Pattern;

/** 判题前为函数式提交自动补充依赖和标准输入输出入口。 */
public final class JudgeCodePreparer {

    private static final Pattern MAIN_IDENTIFIER = Pattern.compile("(?<![\\w$])main(?![\\w$])");
    private static final Pattern PYTHON_MAIN_GUARD = Pattern.compile(
        "\\bif\\s+__name__\\s*==\\s*__MAIN__|\\bif\\s+__MAIN__\\s*==\\s*__name__");
    private static final Pattern JAVASCRIPT_IO = Pattern.compile(
        "\\bprocess\\s*\\.\\s*(?:stdin|stdout|stderr)\\b|\\breadFileSync\\s*\\(\\s*[01]\\b");

    private JudgeCodePreparer() {
    }

    public static String prepare(JudgeLanguage language, String submittedCode, String completeTemplate) {
        String code = submittedCode == null ? "" : submittedCode;
        if (hasHarness(language, code)) {
            return code.stripTrailing();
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

    public static boolean hasHarness(JudgeLanguage language, String code) {
        return code != null && code.contains(language.harnessMarker());
    }

    public static String stripHarness(JudgeLanguage language, String code) {
        if (code == null) {
            return null;
        }
        int markerIndex = code.indexOf(language.harnessMarker());
        return markerIndex < 0 ? code : code.substring(0, markerIndex).stripTrailing();
    }

    public static boolean hasEntrypoint(JudgeLanguage language, String code) {
        if (code != null && code.contains(language.harnessMarker())) {
            return true;
        }
        String source = maskCommentsAndStrings(language, code == null ? "" : code);
        if (MAIN_IDENTIFIER.matcher(source).find()) {
            return true;
        }
        return switch (language) {
            case PYTHON -> PYTHON_MAIN_GUARD.matcher(source).find();
            case JAVASCRIPT -> JAVASCRIPT_IO.matcher(source).find();
            default -> false;
        };
    }

    /**
     * Comments and literals cannot define an entrypoint. Masking them prevents ordinary
     * text such as {@code "int main()"} from being rejected while still checking executable code.
     */
    private static String maskCommentsAndStrings(JudgeLanguage language, String source) {
        char[] masked = source.toCharArray();
        int index = 0;
        while (index < masked.length) {
            char current = source.charAt(index);
            if (language == JudgeLanguage.PYTHON && current == '#') {
                index = blankLineComment(source, masked, index);
                continue;
            }
            if (current == '/' && index + 1 < source.length()) {
                char next = source.charAt(index + 1);
                if (next == '/') {
                    index = blankLineComment(source, masked, index);
                    continue;
                }
                if (next == '*') {
                    index = blankBlockComment(language, source, masked, index);
                    continue;
                }
            }
            if (language == JudgeLanguage.RUST) {
                int rawEnd = rustRawStringEnd(source, index);
                if (rawEnd >= 0) {
                    blank(masked, index, rawEnd);
                    writePlaceholder(masked, index, rawEnd, "S");
                    index = rawEnd;
                    continue;
                }
            }
            if (language == JudgeLanguage.CPP) {
                int rawEnd = cppRawStringEnd(source, index);
                if (rawEnd >= 0) {
                    blank(masked, index, rawEnd);
                    writePlaceholder(masked, index, rawEnd, "S");
                    index = rawEnd;
                    continue;
                }
            }
            boolean quote = current == '"' || current == '\''
                || (language == JudgeLanguage.JAVASCRIPT && current == '`');
            if (!quote || cppDigitSeparator(language, source, index)) {
                index++;
                continue;
            }

            int quoteLength = tripleQuoted(language, source, index) ? 3 : 1;
            int contentStart = index + quoteLength;
            int closing = findClosingQuote(source, contentStart, current, quoteLength);
            int literalEnd = closing < 0 ? source.length() : closing + quoteLength;
            int contentEnd = closing < 0 ? source.length() : closing;
            blank(masked, index, literalEnd);
            boolean pythonGuardLiteral = language == JudgeLanguage.PYTHON
                && "__main__".equals(source.substring(contentStart, contentEnd));
            writePlaceholder(masked, index, literalEnd, pythonGuardLiteral ? "__MAIN__" : "S");
            index = literalEnd;
        }
        return new String(masked);
    }

    private static int blankLineComment(String source, char[] masked, int start) {
        int end = start;
        while (end < source.length() && source.charAt(end) != '\n' && source.charAt(end) != '\r') {
            masked[end++] = ' ';
        }
        return end;
    }

    private static int blankBlockComment(JudgeLanguage language, String source, char[] masked, int start) {
        int depth = 1;
        int index = start + 2;
        while (index < source.length() && depth > 0) {
            if (language == JudgeLanguage.RUST && index + 1 < source.length()
                && source.charAt(index) == '/' && source.charAt(index + 1) == '*') {
                masked[index++] = ' ';
                masked[index++] = ' ';
                depth++;
            } else if (index + 1 < source.length()
                && source.charAt(index) == '*' && source.charAt(index + 1) == '/') {
                masked[index++] = ' ';
                masked[index++] = ' ';
                depth--;
            } else {
                char current = source.charAt(index);
                masked[index] = current == '\n' || current == '\r' ? current : ' ';
                index++;
            }
        }
        return index;
    }

    private static int findClosingQuote(String source, int start, char quote, int quoteLength) {
        int index = start;
        while (index < source.length()) {
            if (quoteLength == 3) {
                if (index + 3 <= source.length()
                    && source.charAt(index) == quote
                    && source.charAt(index + 1) == quote
                    && source.charAt(index + 2) == quote) {
                    return index;
                }
            } else if (source.charAt(index) == quote && !isEscaped(source, index)) {
                return index;
            }
            index++;
        }
        return -1;
    }

    private static boolean isEscaped(String source, int index) {
        int slashes = 0;
        for (int cursor = index - 1; cursor >= 0 && source.charAt(cursor) == '\\'; cursor--) {
            slashes++;
        }
        return slashes % 2 == 1;
    }

    private static boolean tripleQuoted(JudgeLanguage language, String source, int start) {
        if (language != JudgeLanguage.PYTHON && language != JudgeLanguage.JAVA) {
            return false;
        }
        char quote = source.charAt(start);
        return start + 2 < source.length()
            && source.charAt(start + 1) == quote
            && source.charAt(start + 2) == quote;
    }

    private static boolean cppDigitSeparator(JudgeLanguage language, String source, int index) {
        return language == JudgeLanguage.CPP && source.charAt(index) == '\''
            && index > 0 && index + 1 < source.length()
            && Character.isDigit(source.charAt(index - 1))
            && Character.isDigit(source.charAt(index + 1));
    }

    private static int cppRawStringEnd(String source, int start) {
        if (source.charAt(start) != 'R' || start + 1 >= source.length() || source.charAt(start + 1) != '"') {
            return -1;
        }
        int delimiterStart = start + 2;
        int delimiterEnd = source.indexOf('(', delimiterStart);
        if (delimiterEnd < 0) {
            return -1;
        }
        String closing = ")" + source.substring(delimiterStart, delimiterEnd) + "\"";
        int close = source.indexOf(closing, delimiterEnd + 1);
        return close < 0 ? source.length() : close + closing.length();
    }

    private static int rustRawStringEnd(String source, int start) {
        int cursor = start;
        char current = source.charAt(cursor);
        if ((current == 'b' || current == 'c') && cursor + 1 < source.length()
            && source.charAt(cursor + 1) == 'r') {
            cursor++;
            current = 'r';
        }
        if (current != 'r') {
            return -1;
        }
        cursor++;
        int hashes = 0;
        while (cursor < source.length() && source.charAt(cursor) == '#') {
            hashes++;
            cursor++;
        }
        if (cursor >= source.length() || source.charAt(cursor) != '"') {
            return -1;
        }
        String closing = "\"" + "#".repeat(hashes);
        int close = source.indexOf(closing, cursor + 1);
        return close < 0 ? source.length() : close + closing.length();
    }

    private static void blank(char[] masked, int start, int end) {
        for (int index = start; index < end; index++) {
            char current = masked[index];
            if (current != '\n' && current != '\r') {
                masked[index] = ' ';
            }
        }
    }

    private static void writePlaceholder(char[] masked, int start, int end, String placeholder) {
        int length = Math.min(placeholder.length(), end - start);
        for (int index = 0; index < length; index++) {
            masked[start + index] = placeholder.charAt(index);
        }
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
