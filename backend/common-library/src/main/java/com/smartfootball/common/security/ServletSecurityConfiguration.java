package com.smartfootball.common.security;

import com.smartfootball.common.tenant.TenantOperations;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class ServletSecurityConfiguration {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, TenantOperations tenants,
            @Value("${sfa.security.require-staff-mfa:true}") boolean staffMfa) throws Exception {
        var converter = new JwtAuthenticationConverter(); converter.setJwtGrantedAuthoritiesConverter(new KeycloakRolesConverter());
        return http.csrf(csrf -> csrf.disable()).sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health", "/actuator/health/**", "/api/v1/auth/config").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/payment-webhooks/youcanpay/*").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN").anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .addFilterAfter(new TenantAuthenticationFilter(tenants, staffMfa), BearerTokenAuthenticationFilter.class)
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                .build();
    }
}
