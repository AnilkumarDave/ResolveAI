package com.anilkumar.resolveai.analysis;

public class AiServiceException extends RuntimeException {
    public AiServiceException() {
        super("AI analysis service is unavailable or returned an invalid response");
    }
}
