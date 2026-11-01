package com.smartfootball.gateway;

import com.smartfootball.common.security.JwtSupport;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class GatewayConfiguration {
    @Bean
    RouteLocator routes(RouteLocatorBuilder builder,
            @Value("${services.academy}") String academy, @Value("${services.player}") String player,
            @Value("${services.training}") String training, @Value("${services.video}") String video,
            @Value("${services.analytics}") String analytics, @Value("${services.notification}") String notification,
            @Value("${services.medical}") String medical, @Value("${services.payment}") String payment) {
        return builder.routes()
                .route("academy", r -> r.path("/api/v1/academies", "/api/v1/academies/**",
                        "/api/v1/teams", "/api/v1/teams/**", "/api/v1/access/**").uri(academy))
                .route("players", r -> r.path("/api/v1/players", "/api/v1/players/**").uri(player))
                .route("training", r -> r.path("/api/v1/training-sessions", "/api/v1/training-sessions/**",
                        "/api/v1/matches", "/api/v1/matches/**").uri(training))
                .route("videos", r -> r.path("/api/v1/videos", "/api/v1/videos/**").uri(video))
                .route("analytics", r -> r.path("/api/v1/analytics", "/api/v1/analytics/**").uri(analytics))
                .route("notifications", r -> r.path("/api/v1/notifications", "/api/v1/notifications/**")
                        .uri(notification))
                .route("medical", r -> r.path("/api/v1/medical-records", "/api/v1/medical-records/**").uri(medical))
                .route("payments", r -> r.path("/api/v1/payments", "/api/v1/payments/**").uri(payment))
                .build();
    }

    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwks,
            @Value("${app.security.audience:sfa-backend}") String audience) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwks).build();
        decoder.setJwtValidator(JwtSupport.validator(issuer, audience));
        return decoder;
    }

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http, CorsConfigurationSource cors) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(JwtSupport.authorities());
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .cors(configuration -> configuration.configurationSource(cors))
                .authorizeExchange(requests -> requests
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .pathMatchers("/actuator/**").hasRole("ADMIN")
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(
                        new ReactiveJwtAuthenticationConverterAdapter(converter))))
                .build();
    }

    @Bean
    CorsConfigurationSource cors(@Value("${app.cors.allowed-origins}") List<String> origins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
