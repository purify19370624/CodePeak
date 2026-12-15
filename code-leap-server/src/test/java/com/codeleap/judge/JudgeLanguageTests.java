package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JudgeLanguageTests {

    @Test
    void appliesLanguageMinimumsForExtremelySmallProblemLimits() {
        assertEquals(1_000, JudgeLanguage.JAVA.effectiveTimeLimitMs(100));
        assertEquals(128, JudgeLanguage.JAVA.effectiveMemoryLimitMb(16));
        assertEquals(500, JudgeLanguage.JAVASCRIPT.effectiveTimeLimitMs(100));
        assertEquals(64, JudgeLanguage.JAVASCRIPT.effectiveMemoryLimitMb(16));
        assertEquals(300, JudgeLanguage.PYTHON.effectiveTimeLimitMs(100));
    }

    @Test
    void keepsNormalProblemLimitsAndLanguageMultipliers() {
        assertEquals(2_000, JudgeLanguage.JAVA.effectiveTimeLimitMs(1_000));
        assertEquals(512, JudgeLanguage.JAVA.effectiveMemoryLimitMb(256));
        assertEquals(1_000, JudgeLanguage.CPP.effectiveTimeLimitMs(1_000));
        assertEquals(256, JudgeLanguage.CPP.effectiveMemoryLimitMb(256));
    }
}
