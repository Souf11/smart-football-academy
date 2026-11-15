package com.smartfootball.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.Collection;
import java.util.Set;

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
}
