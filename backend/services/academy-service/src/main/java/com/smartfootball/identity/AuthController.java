package com.smartfootball.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/v1/auth")
public class AuthController {
    private final String issuer;
    public AuthController(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) { this.issuer = issuer; }
    @GetMapping("/config")
    public Map<String, Object> config() { return Map.of("issuer", issuer, "webClientId", "sfa-frontend", "mobileClientId", "sfa-mobile", "flow", "authorization_code", "pkce", "S256", "staffAcr", "2"); }
    @GetMapping("/me") @PreAuthorize("isAuthenticated()")
    public Map<String, Object> me(@AuthenticationPrincipal Jwt token, Authentication authentication) {
        var result = new LinkedHashMap<String, Object>();
        for (String key : List.of("sub", "given_name", "family_name", "email", "email_verified", "phone_number", "academy_id", "team_ids", "player_ids", "realm_access", "acr"))
            if (token.hasClaim(key)) result.put(key, token.getClaim(key));
        AuthenticatedUserView.from(token, authentication).addTo(result);
        return result;
    }
}
