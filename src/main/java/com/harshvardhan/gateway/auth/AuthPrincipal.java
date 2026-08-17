package com.harshvardhan.gateway.auth;

/** The authenticated caller, resolved from the API key on every request. */
public record AuthPrincipal(String keyId, String owner) {
}
