package com.harshvardhan.gateway.auth;

/** Per-request principal, set by {@link ApiKeyAuthFilter} and read by downstream services. */
public final class AuthContext {

    private static final ThreadLocal<AuthPrincipal> CURRENT = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(AuthPrincipal principal) {
        CURRENT.set(principal);
    }

    public static AuthPrincipal get() {
        AuthPrincipal principal = CURRENT.get();
        if (principal == null) {
            throw new IllegalStateException("No authenticated principal on this thread");
        }
        return principal;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
