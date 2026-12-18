package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void leavesCompleteMainUntouched() {
        String complete = "int main() { return 0; }";
        assertEquals(complete, JudgeCodePreparer.prepare(JudgeLanguage.CPP, complete, "ignored"));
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
}
