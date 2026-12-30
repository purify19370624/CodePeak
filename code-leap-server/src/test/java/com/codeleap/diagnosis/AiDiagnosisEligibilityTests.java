package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AiDiagnosisEligibilityTests {
    @Test
    void onlyCreatesDiagnosisForSupportedCodeFailures() {
        assertTrue(AiDiagnosisEligibility.accepts("WA"));
        assertTrue(AiDiagnosisEligibility.accepts("TLE"));
        assertTrue(AiDiagnosisEligibility.accepts("RE"));
        assertTrue(AiDiagnosisEligibility.accepts("CE"));
        assertFalse(AiDiagnosisEligibility.accepts("AC"));
        assertTrue(AiDiagnosisEligibility.accepts("MLE"));
        assertTrue(AiDiagnosisEligibility.accepts("OLE"));
        assertFalse(AiDiagnosisEligibility.accepts("SE"));
    }
}
