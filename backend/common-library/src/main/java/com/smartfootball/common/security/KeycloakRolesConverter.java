package com.smartfootball.common.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import java.util.*;

public class KeycloakRolesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {
    private static final Set<String> ALLOWED = Set.of("SFA_STAFF", "SUPER_ADMIN", "ADMIN", "TECHNICAL_DIRECTOR", "COACH", "MEDICAL", "ANALYST", "PLAYER", "PARENT", "SCOUT");
    @Override public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>(new JwtGrantedAuthoritiesConverter().convert(jwt));
        Object access = jwt.getClaims().get("realm_access");
        if (access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles) {
            roles.stream().filter(String.class::isInstance).map(String.class::cast).filter(ALLOWED::contains)
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role)).forEach(authorities::add);
        }
        return authorities;
    }
}
