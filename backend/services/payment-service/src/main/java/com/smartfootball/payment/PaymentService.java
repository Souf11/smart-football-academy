package com.smartfootball.payment;

import com.smartfootball.common.security.Actor;
import com.smartfootball.common.web.PageBounds;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PaymentService {
    private final PaymentRepository repository;
    private final PlayerDirectory players;

    PaymentService(PaymentRepository repository, PlayerDirectory players) {
        this.repository = repository;
        this.players = players;
    }

    PageResponse<PaymentResponse> list(UUID playerId, UUID teamId, int page, int size, Jwt jwt) {
        requireRead(Actor.from(jwt), playerId);
        PageBounds.validate(page, size);
        return PageResponse.from(repository.findByPlayerIdAndTeamId(playerId, teamId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dueDate", "id")))
                .map(PaymentResponse::from));
    }

    PaymentResponse get(UUID id, Jwt jwt) {
        Payment payment = find(id);
        requireRead(Actor.from(jwt), payment.playerId);
        return PaymentResponse.from(payment);
    }

    @Transactional
    PaymentResponse create(CreatePayment request, Jwt jwt) {
        requireAdmin(Actor.from(jwt));
        players.requirePlayer(request.playerId(), request.teamId(), jwt);
        return PaymentResponse.from(repository.save(new Payment(request)));
    }

    @Transactional
    PaymentResponse updateStatus(UUID id, UpdatePaymentStatus request, Jwt jwt) {
        requireAdmin(Actor.from(jwt));
        Payment payment = find(id);
        payment.status = request.status();
        return PaymentResponse.from(payment);
    }

    private Payment find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NoSuchElementException("Payment not found"));
    }

    private void requireAdmin(Actor actor) {
        if (!actor.roles().contains("ADMIN")) { throw new AccessDeniedException("Only administrators may manage payments"); }
    }

    private void requireRead(Actor actor, UUID playerId) {
        boolean family = (actor.roles().contains("PLAYER") || actor.roles().contains("PARENT"))
                && actor.playerIds().contains(playerId);
        if (!actor.isAdmin() && !family) {
            throw new AccessDeniedException("Access to this payment is not permitted");
        }
    }
}
