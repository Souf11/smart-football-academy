package com.smartfootball.payment;

import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

/** Server-side YouCan Pay adapter. Card data is collected by the provider's yp.js, never this API. */
@Component
class YouCanPayClient {
    private final RestClient client;
    private final String privateKey;
    private final String publicKey;
    private final boolean sandbox;
    @Autowired YouCanPayClient(@Value("${sfa.payment.youcanpay.private-key:}") String privateKey,
                               @Value("${sfa.payment.youcanpay.public-key:}") String publicKey,
                               @Value("${sfa.payment.youcanpay.sandbox:false}") boolean sandbox) {
        this(buildClient(), privateKey, publicKey, sandbox);
    }
    YouCanPayClient(RestClient client, String privateKey, String publicKey, boolean sandbox) {
        this.client = client; this.privateKey = privateKey; this.publicKey = publicKey; this.sandbox = sandbox;
    }
    private static RestClient buildClient() {
        JdkClientHttpRequestFactory request = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        request.setReadTimeout(Duration.ofSeconds(8));
        return RestClient.builder().baseUrl("https://youcanpay.com").requestFactory(request).build();
    }
    record Token(String transactionId, String token, String publicKey, boolean sandbox) {}
    Token tokenize(Payment payment) {
        configured();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("pri_key", privateKey); form.add("order_id", payment.getId().toString());
        form.add("amount", payment.getAmount().movePointRight(2).toBigIntegerExact().toString()); form.add("currency", "MAD");
        form.add("metadata[academy_id]", payment.getAcademyId().toString()); form.add("metadata[payment_id]", payment.getId().toString());
        try {
            JsonNode response = client.post().uri(sandbox ? "/sandbox/api/tokenize" : "/api/tokenize")
                    .accept(MediaType.APPLICATION_JSON).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(JsonNode.class);
            if (response == null) throw new IllegalArgumentException();
            String transactionId = UUID.fromString(response.path("transaction_id").asString("")).toString();
            JsonNode tokenNode = response.path("token");
            String token = tokenNode.isString() ? tokenNode.asString("") : tokenNode.path("id").asString("");
            if (!token.matches("[A-Za-z0-9_-]{1,255}")) throw new IllegalArgumentException();
            return new Token(transactionId, token, publicKey, sandbox);
        } catch (RestClientException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The payment provider could not create a checkout");
        }
    }
    JsonNode transaction(UUID transactionId) {
        configured();
        // The provider documents API v2 transaction verification for live keys only.
        if (sandbox) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Sandbox transaction verification requires a provider-supported verification endpoint; live settlement is disabled in sandbox mode");
        try {
            JsonNode response = client.get().uri("/api/v2/transactions/{id}", transactionId).accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBasicAuth(privateKey, "")).retrieve().body(JsonNode.class);
            if (response == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The payment provider returned no transaction");
            return response;
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The payment provider could not verify this transaction");
        }
    }
    void verifySignature(byte[] body, String supplied) {
        configured();
        if (body.length > 65536 || supplied == null || !supplied.matches("[a-fA-F0-9]{64}"))
            throw new org.springframework.security.access.AccessDeniedException("Invalid payment webhook signature");
        try {
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(privateKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            if (!MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(supplied)))
                throw new org.springframework.security.access.AccessDeniedException("Invalid payment webhook signature");
        } catch (java.security.GeneralSecurityException ex) { throw new IllegalStateException("Webhook signature verification is unavailable", ex); }
    }
    String publicKey() { return publicKey; }
    boolean sandbox() { return sandbox; }
    private void configured() {
        if (privateKey.isBlank() || publicKey.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "YouCan Pay merchant credentials are not configured");
        if (sandbox != privateKey.startsWith("pri_sandbox_") || sandbox != publicKey.startsWith("pub_sandbox_"))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment keys do not match the selected provider environment");
    }
}
