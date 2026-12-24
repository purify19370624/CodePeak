package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JudgeCodePreparerTests {

    @Test
    void appendsCppHarnessWithoutChangingSubmittedFunction() {
        String template = """
            #include <bits/stdc++.h>
            using namespace std;
            class Solution { public: long long add(long long a, long long b) { return {}; } };
            /* __CODELEAP_HARNESS_START__ */
            int main() { return 0; }
            """;
        String draft = "class Solution { public: long long add(long long a, long long b) { return a + b; } };";
        String prepared = JudgeCodePreparer.prepare(JudgeLanguage.CPP, draft, template);

        assertTrue(prepared.startsWith("#include <bits/stdc++.h>"));
        assertTrue(prepared.contains("return a + b;"));
        assertTrue(prepared.contains("/* __CODELEAP_HARNESS_START__ */\nint main()"));
    }

    @Test
    void embeddedReferenceHarnessWrapsMethodOnlySubmissionWithoutDuplicatingItself() {
        String reference = """
            #include <bits/stdc++.h>
            using namespace std;
            class Solution { public: long long add(long long a, long long b) { return a + b; } };
            /* __CODELEAP_HARNESS_START__ */
            int main() { return 0; }
            """;
        assertTrue(JudgeCodePreparer.hasHarness(JudgeLanguage.CPP, reference));
        String methodOnly = "class Solution { public: long long add(long long a, long long b) { return a + b; } };";
        String prepared = JudgeCodePreparer.prepare(JudgeLanguage.CPP, methodOnly, reference);

        assertEquals(reference.stripTrailing(), JudgeCodePreparer.prepare(JudgeLanguage.CPP, reference, reference));
        assertTrue(prepared.contains("return a + b;"));
        assertTrue(prepared.contains("/* __CODELEAP_HARNESS_START__ */\nint main()"));
        assertEquals(1, prepared.lines().filter(line -> line.contains("int main()")).count());
        assertFalse(JudgeCodePreparer.stripHarness(JudgeLanguage.CPP, reference)
            .contains("__CODELEAP_HARNESS_START__"));
    }

    @Test
    void appendsSystemHarnessAfterUserMainSoConflictingEntrypointsCannotRun() {
        String template = """
            #include <bits/stdc++.h>
            class Solution { public: int add(int a, int b) { return 0; } };
            /* __CODELEAP_HARNESS_START__ */
            int main() { return 0; }
            """;
        String submitted = "int main() { return 0; }";

        String prepared = JudgeCodePreparer.prepare(JudgeLanguage.CPP, submitted, template);

        assertEquals(2, prepared.lines().filter(line -> line.contains("int main()")).count());
        assertTrue(prepared.contains("/* __CODELEAP_HARNESS_START__ */\nint main()"));
    }

    @Test
    void addsRustStructPreambleForFunctionDraft() {
        String template = """
            struct Solution;
            impl Solution { pub fn add(a: i64, b: i64) -> i64 { 0 } }
            // __CODELEAP_HARNESS_START__
            fn main() {}
            """;
        String prepared = JudgeCodePreparer.prepare(JudgeLanguage.RUST,
            "impl Solution { pub fn add(a: i64, b: i64) -> i64 { a + b } }", template);
        assertTrue(prepared.startsWith("struct Solution;"));
        assertTrue(prepared.contains("// __CODELEAP_HARNESS_START__\nfn main()"));
    }

    @Test
    void detectsEntrypointsAcrossAllFiveLanguages() {
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.CPP,
            "int main() { return 0; }"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVA,
            "class Main { public static void main(String[] args) {} }"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.PYTHON,
            "def main():\n    pass"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.PYTHON,
            "if __name__ == '__main__':\n    solve()"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.PYTHON,
            "if '__main__' == __name__:\n    solve()"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.RUST, "fn main() {}"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVASCRIPT,
            "function main() {}"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVASCRIPT,
            "const main = () => {};"));
        assertTrue(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVASCRIPT,
            "const input = process.stdin.read();"));
    }

    @Test
    void ignoresEntrypointTextInCommentsAndStringLiterals() {
        assertFalse(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.CPP, """
            // int main() {}
            class Solution { public: const char* value() { return "int main()"; } };
            """));
        assertFalse(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVA, """
            class Solution {
                /* public static void main(String[] args) {} */
                String value() { return "static void main()"; }
            }
            """));
        assertFalse(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.PYTHON,
            "class Solution:\n"
                + "    # def main(): pass\n"
                + "    def value(self):\n"
                + "        return \"if __name__ == '__main__':\""));
        assertFalse(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.RUST, """
            // fn main() {}
            impl Solution {
                pub fn text() -> &'static str { r#"fn main() {}"# }
            }
            """));
        assertFalse(JudgeCodePreparer.hasEntrypoint(JudgeLanguage.JAVASCRIPT, """
            // function main() {}
            var value = function () { return `const main = () => {}`; };
            """));
    }
}
