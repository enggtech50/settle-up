package com.techengg.settleup.security.model;

import java.io.Serializable;

/**
 * The authenticated principal, always derived from the verified server-side session, never from request input.
 * Inject in controllers with {@code @AuthenticationPrincipal CurrentUser user}.
 */
public record CurrentUser(String userId, String email, String displayName, String sessionId) implements Serializable {
}
