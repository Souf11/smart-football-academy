package com.smartfootball.dashboard;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.time.Duration;
import java.util.Map;

@Component
public class DashboardRemoteClient {
    private final Map<String, RestClient> clients;
    public DashboardRemoteClient(@Value("${sfa.dashboard.training-url:http://localhost:8083}") String training,
            @Value("${sfa.dashboard.payment-url:http://localhost:8088}") String payment,
            @Value("${sfa.dashboard.analytics-url:http://localhost:8085}") String analytics,
            @Value("${sfa.dashboard.medical-url:http://localhost:8087}") String medical) {
        clients = Map.of("attendance", client(training), "finance", client(payment), "performance", client(analytics), "medical", client(medical));
    }
    private RestClient client(String base) {
        var factory = new SimpleClientHttpRequestFactory(); factory.setConnectTimeout(Duration.ofMillis(500)); factory.setReadTimeout(Duration.ofMillis(1000));
        return RestClient.builder().baseUrl(base).requestFactory(factory).build();
    }
    public Section read(String service, String path, String token) {
        try {
            Object data = clients.get(service).get().uri(path).headers(h -> h.setBearerAuth(token)).retrieve().body(Object.class);
            return new Section("ok", data);
        } catch (org.springframework.web.client.RestClientException e) { return new Section("unavailable", null); }
    }
    public record Section(String status, Object data) {}
}
