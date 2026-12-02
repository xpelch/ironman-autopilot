package com.ironmanautopilot.data;

public final class GuideDataException extends RuntimeException {
    public GuideDataException(String message) {
        super(message);
    }

    public GuideDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
