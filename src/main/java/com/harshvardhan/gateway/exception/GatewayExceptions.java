package com.harshvardhan.gateway.exception;

public final class GatewayExceptions {

    private GatewayExceptions() {
    }

    public static class UnauthorizedException extends RuntimeException {
        public UnauthorizedException(String message) {
            super(message);
        }
    }

    public static class RateLimitExceededException extends RuntimeException {
        public RateLimitExceededException(String message) {
            super(message);
        }
    }

    public static class PolicyViolationException extends RuntimeException {
        public PolicyViolationException(String message) {
            super(message);
        }
    }

    public static class GuardrailViolationException extends RuntimeException {
        private final String stage;

        public GuardrailViolationException(String stage, String message) {
            super(message);
            this.stage = stage;
        }

        public String getStage() {
            return stage;
        }
    }

    public static class AllProvidersUnavailableException extends RuntimeException {
        public AllProvidersUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
