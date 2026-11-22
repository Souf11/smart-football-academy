package com.smartfootball.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Shared interpretation of the identity provider's authentication assurance claims. */
public final class AuthenticationClaims {
    private static final Set<String> STAFF = Set.of("ROLE_ADMIN", "ROLE_TECHNICAL_DIRECTOR", "ROLE_COACH", "ROLE_MEDICAL", "ROLE_ANALYST", "ROLE_SUPER_ADMIN");
    private AuthenticationClaims() {}
    public static boolean isStaff(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream().anyMatch(a -> STAFF.contains(a.getAuthority()));
    }
    public static boolean hasMfa(Jwt token) {
        Object methods = token.getClaims().get("amr");
        return "2".equals(token.getClaimAsString("acr"))
                || (methods instanceof Collection<?> values && (values.contains("otp") || values.contains("mfa")));
    }
    public static List<UUID> scopeIds(Jwt token, String claimName) {
        Object claim = token.getClaims().get(claimName);
        Collection<?> values = claim instanceof Collection<?> collection ? collection : claim == null ? List.of() : List.of(claim);
        return values.stream().map(AuthenticationClaims::scopeId).filter(Objects::nonNull).distinct().toList();
    }
    private static UUID scopeId(Object value) {
        if (!(value instanceof String text) || text.length() != 36) return null;
        try { return UUID.fromString(text); }
        catch (IllegalArgumentException invalid) { return null; }
    }
}
