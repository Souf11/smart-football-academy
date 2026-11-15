package com.smartfootball.analytics;

import com.fasterxml.jackson.databind.*;
import com.smartfootball.common.tenant.TenantContext;
import java.net.http.HttpClient;
import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Fixed provider endpoint prevents caller-controlled destinations; Redis bounds quota across replicas. */
@Service
class FootballDataClient {
    private final RestClient client;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final int dailyLimit;
    private final AtomicInteger failures = new AtomicInteger();
    private volatile Instant openUntil = Instant.EPOCH;
    FootballDataClient(StringRedisTemplate redis, ObjectMapper mapper,
            @Value("${sfa.football.api-key:}") String apiKey,
            @Value("${sfa.football.daily-request-limit:90}") int dailyLimit) {
        this.redis = redis; this.mapper = mapper; this.apiKey = apiKey; this.dailyLimit = dailyLimit;
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var factory = new JdkClientHttpRequestFactory(http); factory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl("https://v3.football.api-sports.io").requestFactory(factory).build();
    }
    JsonNode fixtures(int league, int season) {
        if (apiKey.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "API-Football integration is not configured");
        String cacheKey = "sfa:football:fixtures:" + league + ":" + season;
        try {
            String cached = redis.opsForValue().get(cacheKey);
            if (cached != null) return mapper.readTree(cached);
            if (openUntil.isAfter(Instant.now())) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Football provider is temporarily unavailable");
            String quota = "sfa:football:quota:" + TenantContext.requireAcademyId() + ":" + LocalDate.now(ZoneOffset.UTC);
            Long count = redis.opsForValue().increment(quota);
            if (count != null && count == 1) redis.expire(quota, Duration.ofDays(2));
            if (count == null || count > dailyLimit) throw new ResponseStatusException(TOO_MANY_REQUESTS, "Daily football data quota reached");
            String body = client.get().uri(uri -> uri.path("/fixtures").queryParam("league", league)
                    .queryParam("season", season).build()).header("x-apisports-key", apiKey)
                    .retrieve().body(String.class);
            if (body == null || body.length() > 2_000_000) throw new IllegalStateException("Invalid provider response size");
            JsonNode response = mapper.readTree(body);
            if (response.path("errors").size() > 0 || !response.path("response").isArray())
                throw new IllegalStateException("Provider returned an error");
            failures.set(0);
            redis.opsForValue().set(cacheKey, body, Duration.ofHours(6));
            return response;
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) {
            if (failures.incrementAndGet() >= 3) openUntil = Instant.now().plusSeconds(30);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Football data is unavailable", ex);
        }
    }
}
