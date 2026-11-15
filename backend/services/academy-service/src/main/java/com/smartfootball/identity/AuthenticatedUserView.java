package com.smartfootball.identity;

import com.smartfootball.common.security.AuthenticationClaims;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.*;

/** UI identity projection; every role and scope comes from the verified authentication. */
public record AuthenticatedUserView(String id, String firstName, String lastName, String email, String phone,
        String role, List<String> roles, List<String> teamIds, List<String> playerIds, String academyId,
        boolean requiresTwoFactor, boolean staffMfaRequired, boolean mfaVerified,
        boolean requiresAcademyAssignment, boolean accessReady) {
    private static final List<String> ROLE_PRECEDENCE = List.of("SUPER_ADMIN", "ADMIN", "TECHNICAL_DIRECTOR", "COACH", "MEDICAL", "ANALYST", "PARENT", "PLAYER", "SCOUT");

    static AuthenticatedUserView from(Jwt token, Authentication authentication) {
        Set<String> granted = new HashSet<>();
        authentication.getAuthorities().forEach(a -> granted.add(a.getAuthority()));
        List<String> roles = ROLE_PRECEDENCE.stream().filter(r -> granted.contains("ROLE_" + r))
                .map(r -> r.toLowerCase(Locale.ROOT)).toList();
        String academy = uuid(token.getClaims().get("academy_id"));
        boolean assigned = academy != null && !TenantContext.SYSTEM.toString().equals(academy);
        boolean staff = AuthenticationClaims.isStaff(authentication), mfa = AuthenticationClaims.hasMfa(token);
        boolean pending = staff && !mfa;
        return new AuthenticatedUserView(token.getSubject(), text(token, "given_name"), text(token, "family_name"),
                token.getClaimAsString("email"), token.getClaimAsString("phone_number"), roles.isEmpty() ? null : roles.getFirst(),
                roles, scope(token, "team_ids"), scope(token, "player_ids"), assigned ? academy : null,
                pending, staff, mfa, !assigned, assigned && !roles.isEmpty() && !pending);
    }
    private static String text(Jwt token, String key) { return Objects.requireNonNullElse(token.getClaimAsString(key), ""); }
    private static String uuid(Object value) {
        if (!(value instanceof String text)) return null;
        try { return UUID.fromString(text).toString(); }
        catch (IllegalArgumentException invalid) { return null; }
    }
    private static List<String> scope(Jwt token, String key) {
        Object claim = token.getClaims().get(key);
        Collection<?> values = claim instanceof Collection<?> collection ? collection : claim == null ? List.of() : List.of(claim);
        return values.stream().map(AuthenticatedUserView::uuid).filter(Objects::nonNull).distinct().toList();
    }
    void addTo(Map<String, Object> response) {
        response.put("id", id); response.put("firstName", firstName); response.put("lastName", lastName);
        response.put("email", email); response.put("phone", phone); response.put("role", role); response.put("roles", roles);
        response.put("teamIds", teamIds); response.put("playerIds", playerIds); response.put("academyId", academyId);
        response.put("requiresTwoFactor", requiresTwoFactor); response.put("staffMfaRequired", staffMfaRequired);
        response.put("mfaVerified", mfaVerified); response.put("requiresAcademyAssignment", requiresAcademyAssignment);
        response.put("accessReady", accessReady);
    }
}
