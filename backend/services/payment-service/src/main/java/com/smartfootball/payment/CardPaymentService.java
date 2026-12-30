package com.smartfootball.payment;

import tools.jackson.databind.JsonNode;
import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
class CardPaymentService {
    private final PaymentRepository payments;
    private final CardAttemptRepository attempts;
    private final PaymentWebhookRepository webhooks;
    private final YouCanPayClient provider;
    private final AccessControl access;
    private final EventPublisher events;
    private final PaymentService paymentService;
    CardPaymentService(PaymentRepository payments, CardAttemptRepository attempts, PaymentWebhookRepository webhooks,
                       YouCanPayClient provider, AccessControl access, EventPublisher events, PaymentService paymentService) {
        this.payments = payments; this.attempts = attempts; this.webhooks = webhooks; this.provider = provider;
        this.access = access; this.events = events; this.paymentService = paymentService;
    }
    record CheckoutView(UUID paymentId, UUID transactionId, String token, String publicKey, boolean sandbox, String status) {}
    private CheckoutView view(CardAttempt attempt) { return new CheckoutView(attempt.getPaymentId(), attempt.getProviderTransactionId(), attempt.getToken(), provider.publicKey(), provider.sandbox(), attempt.getStatus()); }
    @Transactional CheckoutView checkout(UUID paymentId, String key) {
        Payment payment = payments.findForUpdate(paymentId).orElseThrow(() -> new NotFoundException("Payment not found"));
        if (!access.isAdmin() && !access.isFamilyOf(payment.getPlayerId())) throw new AccessDeniedException("Payment belongs to another family");
        var existing = attempts.findByCheckoutKey(key);
        if (existing.isPresent()) {
            if (!existing.get().getPaymentId().equals(paymentId)) throw new ConflictException("Idempotency key belongs to another invoice");
            return view(existing.get());
        }
        if (!payment.getStatus().equals("PENDING")) throw new ConflictException("Only pending invoices can be paid");
        var pending = attempts.findFirstByPaymentIdAndStatusOrderByCreatedAtDesc(paymentId, "PENDING");
        if (pending.isPresent()) return view(pending.get());
        YouCanPayClient.Token token = provider.tokenize(payment);
        CardAttempt attempt = new CardAttempt(); attempt.setPaymentId(paymentId); attempt.setProviderTransactionId(UUID.fromString(token.transactionId()));
        attempt.setToken(token.token()); attempt.setCheckoutKey(key); attempts.saveAndFlush(attempt);
        payment.setOnlinePending(true); payments.saveAndFlush(payment);
        return view(attempt);
    }
    @Transactional void webhook(JsonNode body) {
        String eventId = body.path("id").asString(""); String type = body.path("event_name").asString("");
        if (eventId.isBlank() || eventId.length() > 255 || !body.has("sandbox") || body.path("sandbox").asBoolean() != provider.sandbox())
            throw new IllegalArgumentException("Invalid webhook envelope or provider environment");
        if (!(type.equals("transaction.paid") || type.equals("transaction.failed"))) return;
        if (webhooks.existsByProviderEventId(eventId)) return;
        JsonNode payload = body.path("payload");
        if (!TenantContext.requireAcademyId().toString().equals(payload.path("metadata").path("academy_id").asString("")))
            throw new AccessDeniedException("Payment notification belongs to another academy");
        UUID transactionId = UUID.fromString(payload.path("transaction").path("id").asString(""));
        CardAttempt attempt = attempts.findByProviderTransactionId(transactionId).orElseThrow(() -> new NotFoundException("Checkout not found"));
        Payment payment = payments.findForUpdate(attempt.getPaymentId()).orElseThrow(() -> new NotFoundException("Payment not found"));
        JsonNode verified = provider.transaction(transactionId);
        if (!transactionId.toString().equals(verified.path("id").asString("")) || !payment.getId().toString().equals(verified.path("order_id").asString(""))
                || !verified.path("is_live_mode").asBoolean() || !"MAD".equals(verified.path("amount").path("currency").asString(""))
                || payment.getAmount().compareTo(new BigDecimal(verified.path("amount").path("amount").asString(""))) != 0)
            throw new AccessDeniedException("Verified payment identity, currency, or amount does not match the invoice");
        String providerStatus = verified.path("status").asString("");
        if (type.equals("transaction.paid")) {
            if (!providerStatus.equals("paid")) throw new ResponseStatusException(HttpStatus.CONFLICT, "Provider has not confirmed this payment");
            if (payment.getStatus().equals("PAID") && transactionId.toString().equals(payment.getSettlementReference())) {
                // A distinct delivery for an already applied transaction is safe to acknowledge.
            } else {
                if (!payment.getStatus().equals("PENDING")) throw new ConflictException("Invoice cannot accept another payment; reconciliation is required");
                payment.setStatus("PAID"); payment.setMode("YOUCANPAY"); payment.setSettlementReference(transactionId.toString());
                payment.setIdempotencyKey("youcanpay:" + transactionId); payment.setPaidAt(Instant.now()); payment.setReceivedBy("provider:youcanpay");
                payment.setOnlinePending(false); attempt.setStatus("PAID"); payments.saveAndFlush(payment);
                events.publish("payment.received", paymentService.event(payment));
            }
        } else {
            if (!(providerStatus.equals("failed") || providerStatus.equals("canceled"))) throw new ResponseStatusException(HttpStatus.CONFLICT, "Provider has not confirmed a failed transaction");
            if (!payment.getStatus().equals("PAID")) {
                attempt.setStatus("FAILED"); payment.setOnlinePending(false);
                events.publish("payment.failed", paymentService.event(payment));
            }
        }
        PaymentWebhook handled = new PaymentWebhook(); handled.setProviderEventId(eventId); handled.setProviderTransactionId(transactionId);
        webhooks.saveAndFlush(handled);
    }
}
