package com.codeleap.diagnosis;

public class AiDiagnosisException extends RuntimeException {
    private final String code;
    private final boolean retryable;
    private final String publicMessage;

    public AiDiagnosisException(String code, boolean retryable, String publicMessage) {
        super(code);
        this.code = code;
        this.retryable = retryable;
        this.publicMessage = publicMessage;
    }

    public String code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    public String publicMessage() {
        return publicMessage;
    }
}
