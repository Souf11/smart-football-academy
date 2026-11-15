package com.smartfootball.identity;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfootball.common.api.*;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.data.domain.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service @Transactional(readOnly = true)
class InvitationService {
    private final InvitationRepository invitations;
    private final KeycloakMembershipProvisioner provisioner;
    private final ObjectMapper mapper;
    private final EventPublisher events;
    private final AccessControl access;
    InvitationService(InvitationRepository invitations, KeycloakMembershipProvisioner provisioner, ObjectMapper mapper, EventPublisher events, AccessControl access) {
        this.invitations = invitations; this.provisioner = provisioner; this.mapper = mapper; this.events = events; this.access = access;
    }
    @Transactional
    InvitationController.Created create(InvitationController.Input input) {
        byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var entity = new Invitation(); entity.email = input.email().trim().toLowerCase(Locale.ROOT); entity.role = input.role();
        entity.tokenHash = hash(token); entity.expiresAt = Instant.now().plus(Duration.ofHours(72)); entity.invitedBy = access.subject();
        try { entity.teamIds = mapper.writeValueAsString(input.teamIds()); entity.playerIds = mapper.writeValueAsString(input.playerIds()); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid invitation scope."); }
        invitations.saveAndFlush(entity);
        String path = "/api/v1/invitations/" + TenantContext.requireAcademyId() + "/" + token + "/accept";
        events.publish("invitation.created", Map.of("invitationId", entity.getId(), "email", entity.email, "role", entity.role, "expiresAt", entity.expiresAt));
        // The opaque token is returned once to the authorized administrator, and is never logged or persisted.
        return new InvitationController.Created(view(entity), path);
    }
    Page<InvitationController.View> list(Pageable page) { return invitations.findAll(page).map(this::view); }
    @Transactional void revoke(UUID id) {
        var invitation = invitations.findById(id).orElseThrow(() -> new NotFoundException("Invitation not found."));
        if (invitation.acceptedAt != null) throw new ConflictException("Accepted invitations cannot be revoked; revoke the account membership instead.");
        invitation.revoked = true;
    }
    @Transactional InvitationController.View accept(UUID academyId, String token, Jwt account) {
        if (!academyId.equals(TenantContext.requireAcademyId())) throw new org.springframework.security.access.AccessDeniedException("Academy mismatch.");
        var invitation = invitations.lockByTokenHash(hash(token)).orElseThrow(() -> new NotFoundException("Invitation not found."));
        if (invitation.acceptedAt != null) {
            if (Objects.equals(invitation.acceptedBy, account.getSubject())) return view(invitation);
            throw new ConflictException("This invitation has already been accepted.");
        }
        if (invitation.revoked || !invitation.expiresAt.isAfter(Instant.now())) throw new ConflictException("This invitation is expired or revoked.");
        if (!Boolean.TRUE.equals(account.getClaim("email_verified")) || !invitation.email.equalsIgnoreCase(account.getClaimAsString("email")))
            throw new org.springframework.security.access.AccessDeniedException("Sign in with the verified email to which this invitation was addressed.");
        try {
            List<UUID> teams = mapper.readValue(invitation.teamIds, new TypeReference<>() {});
            List<UUID> players = mapper.readValue(invitation.playerIds, new TypeReference<>() {});
            provisioner.assign(account.getSubject(), invitation.email, invitation.role, teams, players);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("Invalid stored invitation.", e); }
        invitation.acceptedBy = account.getSubject(); invitation.acceptedAt = Instant.now();
        events.publish("membership.accepted", Map.of("subject", account.getSubject(), "role", invitation.role, "invitationId", invitation.getId()));
        return view(invitation);
    }
    private InvitationController.View view(Invitation i) {
        return new InvitationController.View(i.getId(), i.email, i.role, i.expiresAt, i.acceptedAt, i.revoked, i.getVersion());
    }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
