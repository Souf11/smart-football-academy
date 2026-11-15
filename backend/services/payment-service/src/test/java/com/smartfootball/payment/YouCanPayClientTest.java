package com.smartfootball.payment;

import com.smartfootball.common.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class YouCanPayClientTest {
    @Test void sendsAmountsInMinorUnitsAndKeepsPrivateKeysOnTheServer() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://youcanpay.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build(); UUID transaction = UUID.randomUUID();
        server.expect(requestTo("https://youcanpay.com/api/tokenize")).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("amount=12500"))).andExpect(content().string(containsString("currency=MAD")))
                .andRespond(withSuccess("{\"transaction_id\":\"" + transaction + "\",\"token\":{\"id\":\"token_123\"}}", MediaType.APPLICATION_JSON));
        YouCanPayClient client = new YouCanPayClient(builder.build(), "pri_test_key", "pub_test_key", false);
        Payment payment = new Payment(); payment.setAmount(new BigDecimal("125.00")); ReflectionTestUtils.setField(payment, "academyId", UUID.randomUUID());
        var checkout = client.tokenize(payment);
        assertThat(checkout.token()).isEqualTo("token_123"); assertThat(checkout.publicKey()).isEqualTo("pub_test_key");
        assertThat(checkout.toString()).doesNotContain("pri_test_key"); server.verify();
    }
    @Test void failsClosedWithoutMerchantCredentialsOrWithInvalidWebhookSignatures() {
        YouCanPayClient absent = new YouCanPayClient(RestClient.create(), "", "", false);
        assertThatThrownBy(() -> absent.verifySignature("{}".getBytes(StandardCharsets.UTF_8), "0".repeat(64))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        YouCanPayClient configured = new YouCanPayClient(RestClient.create(), "pri_test_key", "pub_test_key", false);
        assertThatThrownBy(() -> configured.verifySignature("{}".getBytes(StandardCharsets.UTF_8), "0".repeat(64))).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }
}
