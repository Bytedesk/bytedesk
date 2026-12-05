package com.bytedesk.core.push;

public class PushCodeVerificationException extends RuntimeException {

    private final long revokedBefore;

    public PushCodeVerificationException(long revokedBefore) {
        super(revokedBefore > 0 ? "Verification attempts exhausted" : "Verification protection unavailable");
        this.revokedBefore = revokedBefore;
    }

    public boolean isLocked() {
        return revokedBefore > 0;
    }

    public long getRevokedBefore() {
        return revokedBefore;
    }
}
