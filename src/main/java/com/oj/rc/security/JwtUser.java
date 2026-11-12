package com.oj.rc.security;

/**
 * The data we read from a valid token. Controllers receive it with @AuthenticationPrincipal.
 * eventId and junior are only in user tokens (set at user login), they are null in admin tokens.
 */
public record JwtUser(Integer id, String username, String role, String teamId, Integer eventId, Boolean junior) {
}
