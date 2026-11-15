package com.smartfootball.payment;

import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import static com.smartfootball.payment.PaymentDtos.*;

@Service @Transactional(readOnly = true)
class PaymentService {
    private final PaymentRepository payments;
    private final EventPublisher events;
    private final AccessControl access;
    private final PaymentPlayerClient players;
    PaymentService(PaymentRepository payments, EventPublisher events, AccessControl access, PaymentPlayerClient players) {
        this.payments = payments; this.events = events; this.access = access; this.players = players;
    }
    private Payment require(UUID id) { return payments.findById(id).orElseThrow(() -> new NotFoundException("Payment not found")); }
    private void canRead(UUID playerId) { if (!access.isAdmin() && !access.isFamilyOf(playerId)) throw new AccessDeniedException("Payments are restricted to administrators and the player's family"); }
    Page<PaymentView> list(UUID playerId, Pageable page) {
        if (playerId == null) {
            if (!access.isAdmin()) throw new AccessDeniedException("Select your player to view payments");
            return payments.findAll(page).map(PaymentView::of);
        }
        canRead(playerId); return payments.findByPlayerId(playerId, page).map(PaymentView::of);
    }
    PaymentView get(UUID id) { Payment p = require(id); canRead(p.getPlayerId()); return PaymentView.of(p); }
    PaymentSummary summary(UUID playerId) {
        if (playerId == null && !access.isAdmin()) throw new AccessDeniedException("Select your player to view payments");
        if (playerId != null) canRead(playerId);
        return new PaymentSummary("MAD", payments.collected(playerId), payments.pending(playerId, LocalDate.now()), payments.overdue(playerId, LocalDate.now()));
    }
    @Transactional PaymentView create(InvoiceInput input) {
        players.requirePlayer(input.playerId());
        return persistInvoice(input);
    }
    private PaymentView persistInvoice(InvoiceInput input) {
        Payment p = new Payment(); p.setPlayerId(input.playerId()); p.setClientReference(input.clientReference().trim());
        p.setPlanLabel(input.planLabel().trim()); p.setAmount(input.amount().setScale(2, RoundingMode.UNNECESSARY)); p.setDueDate(input.dueDate());
        p.setRecipientEmail(input.recipientEmail()); p.setRecipientSubject(input.recipientSubject());
        return PaymentView.of(payments.saveAndFlush(p));
    }
    @Transactional List<PaymentView> plan(PlanInput input) {
        players.requirePlayer(input.playerId());
        List<PaymentView> result = new ArrayList<>();
        for (int i = 0; i < input.installments(); i++) {
            LocalDate date = input.frequency().equals("MONTHLY") ? input.firstDueDate().plusMonths(i) : input.firstDueDate().plusYears(i);
            result.add(persistInvoice(new InvoiceInput(input.playerId(), input.clientReference() + "-" + (i + 1),
                    input.planLabel() + " " + (i + 1) + "/" + input.installments(), input.installmentAmount(), date,
                    input.recipientEmail(), input.recipientSubject())));
        }
        return List.copyOf(result);
    }
    @Transactional PaymentView update(UUID id, InvoiceUpdate input) {
        Payment p = require(id); requirePending(p);
        if (!Objects.equals(p.getVersion(), input.version())) throw new ConflictException("Invoice version changed");
        p.setPlanLabel(input.planLabel().trim()); p.setAmount(input.amount().setScale(2, RoundingMode.UNNECESSARY)); p.setDueDate(input.dueDate());
        p.setRecipientEmail(input.recipientEmail()); p.setRecipientSubject(input.recipientSubject());
        return PaymentView.of(payments.saveAndFlush(p));
    }
    @Transactional PaymentView settle(UUID id, String idempotencyKey, SettlementInput input) {
        Payment p = require(id);
        if (p.getStatus().equals("PAID") && idempotencyKey.equals(p.getIdempotencyKey())) {
            if (!input.mode().equals(p.getMode()) || !input.reference().equals(p.getSettlementReference()))
                throw new ConflictException("Idempotency key was reused with different settlement data");
            return PaymentView.of(p);
        }
        requirePending(p);
        if (!Objects.equals(p.getVersion(), input.version())) throw new ConflictException("Invoice version changed");
        p.setStatus("PAID"); p.setMode(input.mode()); p.setSettlementReference(input.reference());
        p.setIdempotencyKey(idempotencyKey); p.setPaidAt(Instant.now()); p.setReceivedBy(access.subject());
        payments.saveAndFlush(p);
        events.publish("payment.received", event(p));
        return PaymentView.of(p);
    }
    @Transactional void cancel(UUID id) {
        Payment p = require(id); requirePending(p); p.setStatus("CANCELLED"); payments.saveAndFlush(p);
        events.publish("payment.cancelled", event(p));
    }
    private void requirePending(Payment p) {
        if (!p.getStatus().equals("PENDING")) throw new ConflictException("Only pending invoices can be changed, cancelled, or settled");
        if (p.isOnlinePending()) throw new ConflictException("A card checkout is pending; verify or resolve it before changing this invoice");
    }
    Map<String, Object> event(Payment p) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentId", p.getId()); payload.put("playerId", p.getPlayerId()); payload.put("amount", p.getAmount());
        payload.put("currency", p.getCurrency()); payload.put("dueDate", p.getDueDate());
        if (p.getRecipientEmail() != null && !p.getRecipientEmail().isBlank()) payload.put("recipientEmail", p.getRecipientEmail());
        if (p.getRecipientSubject() != null && !p.getRecipientSubject().isBlank()) payload.put("recipientSubject", p.getRecipientSubject());
        return payload;
    }
    Payment receiptPayment(UUID id) {
        Payment p = require(id); canRead(p.getPlayerId());
        if (!p.getStatus().equals("PAID")) throw new ConflictException("A receipt is available only after a recorded payment");
        return p;
    }
}
