package com.smartfootball.player;

import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.security.AccessControl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import static com.smartfootball.player.PlayerDtos.*;

@Service @Transactional(readOnly = true)
class PlayerService {
    private final PlayerRepository players;
    private final GuardianRepository guardians;
    private final ConsentRepository consents;
    private final PlayerDocumentRepository documents;
    private final PhysicalMeasurementRepository measurements;
    private final EvaluationCriterionRepository criteria;
    private final PlayerEvaluationRepository evaluations;
    private final AccessControl access;
    private final PlayerPermissions permissions;
    private final EventPublisher events;
    private final PlayerTeamMembershipRepository memberships;
    private final PlayerTeamClient teamDirectory;
    PlayerService(PlayerRepository players, GuardianRepository guardians, ConsentRepository consents,
                  PlayerDocumentRepository documents, PhysicalMeasurementRepository measurements,
                  EvaluationCriterionRepository criteria, PlayerEvaluationRepository evaluations,
                  AccessControl access, PlayerPermissions permissions, EventPublisher events,
                  PlayerTeamMembershipRepository memberships, PlayerTeamClient teamDirectory) {
        this.players = players; this.guardians = guardians; this.consents = consents; this.documents = documents;
        this.measurements = measurements; this.criteria = criteria; this.evaluations = evaluations;
        this.access = access; this.permissions = permissions; this.events = events;
        this.memberships = memberships; this.teamDirectory = teamDirectory;
    }
    private PlayerEntity requirePlayer(UUID id) { return players.findById(id).orElseThrow(() -> new NotFoundException("Player not found")); }
    private void version(com.smartfootball.common.persistence.TenantEntity entity, Long expected) {
        if (expected == null || !Objects.equals(entity.getVersion(), expected)) throw new ConflictException("Supply the current version when updating this resource");
    }
    Page<PlayerView> list(UUID teamId, String category, String query, Pageable page) {
        if (permissions.role("COACH") && !permissions.role("ADMIN") && !permissions.role("TECHNICAL_DIRECTOR")
                && (teamId == null || !access.canAccessTeam(teamId)))
            throw new org.springframework.security.access.AccessDeniedException("Coaches must select one of their teams");
        Specification<PlayerEntity> spec = (root, q, cb) -> cb.conjunction();
        if (teamId != null) spec = spec.and(memberOf(teamId));
        if (category != null && !category.isBlank()) spec = spec.and((root, q, cb) -> cb.equal(root.get("category"), category));
        if (query != null && !query.isBlank()) {
            String escaped = query.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            spec = spec.and((root, q, cb) -> cb.or(cb.like(cb.lower(root.get("firstName")), "%" + escaped + "%", '\\'),
                    cb.like(cb.lower(root.get("lastName")), "%" + escaped + "%", '\\')));
        }
        return playerViews(players.findAll(spec, page));
    }
    Page<PlayerView> familyPlayers(org.springframework.security.oauth2.jwt.Jwt jwt, Pageable page) {
        Set<UUID> claimedIds = new HashSet<>();
        addPlayerIds(claimedIds, jwt.getClaims().get("player_id"));
        addPlayerIds(claimedIds, jwt.getClaims().get("player_ids"));
        boolean parent = permissions.role("PARENT");
        boolean player = permissions.role("PLAYER");
        String subject = access.subject();
        Specification<PlayerEntity> family = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (!claimedIds.isEmpty()) predicates.add(root.get("id").in(claimedIds));
            if (player) predicates.add(cb.equal(root.get("subject"), subject));
            if (parent) {
                var linked = query.subquery(UUID.class);
                var guardian = linked.from(Guardian.class);
                linked.select(guardian.get("playerId")).where(cb.equal(guardian.get("subject"), subject),
                        cb.equal(guardian.get("academyId"), root.get("academyId")));
                predicates.add(root.get("id").in(linked));
            }
            return cb.or(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return playerViews(players.findAll(family, page));
    }
    private static void addPlayerIds(Set<UUID> ids, Object claim) {
        Collection<?> values = claim instanceof Collection<?> collection ? collection : claim == null ? List.of() : List.of(claim);
        for (Object value : values) {
            String text = String.valueOf(value);
            try {
                UUID id = UUID.fromString(text);
                if (id.toString().equals(text)) ids.add(id);
            } catch (IllegalArgumentException ignored) {
                // JWT claims can contain IDs from older account data.
            }
        }
    }
    private Page<PlayerView> playerViews(Page<PlayerEntity> result) {
        Map<UUID, List<PlayerTeamMembership>> byPlayer = result.isEmpty() ? Map.of()
                : memberships.findByPlayerIdIn(result.getContent().stream().map(PlayerEntity::getId).toList()).stream()
                    .collect(java.util.stream.Collectors.groupingBy(PlayerTeamMembership::getPlayerId));
        return result.map(player -> PlayerView.of(player, teamIds(player, byPlayer.getOrDefault(player.getId(), List.of()))));
    }
    private Specification<PlayerEntity> memberOf(UUID teamId) {
        return (root, query, cb) -> {
            var additional = query.subquery(UUID.class);
            var membership = additional.from(PlayerTeamMembership.class);
            additional.select(membership.get("playerId")).where(cb.equal(membership.get("teamId"), teamId),
                    cb.equal(membership.get("academyId"), root.get("academyId")));
            return cb.or(cb.equal(root.get("teamId"), teamId), root.get("id").in(additional));
        };
    }
    private List<UUID> teamIds(PlayerEntity player, List<PlayerTeamMembership> additional) {
        var ids = new LinkedHashSet<UUID>();
        if (player.getTeamId() != null) ids.add(player.getTeamId());
        additional.stream().map(PlayerTeamMembership::getTeamId).sorted().forEach(ids::add);
        return List.copyOf(ids);
    }
    private PlayerView view(PlayerEntity player) {
        return PlayerView.of(player, teamIds(player, memberships.findByPlayerIdOrderByTeamId(player.getId())));
    }
    PlayerView get(UUID id) { return view(requirePlayer(id)); }
    List<UUID> rosterIds(UUID teamId) { return players.rosterIds(teamId); }
    List<TeamMembershipView> teams(UUID id) {
        PlayerEntity player = requirePlayer(id);
        return teamIds(player, memberships.findByPlayerIdOrderByTeamId(id)).stream()
                .map(teamId -> new TeamMembershipView(teamId, teamId.equals(player.getTeamId()))).toList();
    }
    @Transactional TeamMembershipView addTeam(UUID id, UUID teamId) {
        PlayerEntity player = requirePlayer(id);
        teamDirectory.requireTeam(teamId);
        if (teamId.equals(player.getTeamId())) return new TeamMembershipView(teamId, true);
        if (memberships.findByPlayerIdAndTeamId(id, teamId).isEmpty()) {
            PlayerTeamMembership membership = new PlayerTeamMembership(); membership.setPlayerId(id); membership.setTeamId(teamId);
            memberships.saveAndFlush(membership);
            assignment(player, teamId, true);
            events.publish("player.updated", view(player));
        }
        return new TeamMembershipView(teamId, false);
    }
    @Transactional void removeTeam(UUID id, UUID teamId) {
        PlayerEntity player = requirePlayer(id);
        if (teamId.equals(player.getTeamId())) throw new ConflictException("Change the primary team through the player profile before removing it");
        memberships.findByPlayerIdAndTeamId(id, teamId).ifPresent(membership -> {
            memberships.delete(membership); memberships.flush();
            assignment(player, teamId, false);
            events.publish("player.updated", view(player));
        });
    }
    private void assignment(PlayerEntity player, UUID teamId, boolean assigned) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("playerId", player.getId()); payload.put("teamId", teamId);
        if (player.getSubject() != null && !player.getSubject().isBlank()) payload.put("subjectId", player.getSubject());
        payload.put("parentSubjectIds", guardians.findByPlayerId(player.getId(), org.springframework.data.domain.PageRequest.of(0, 100)).stream().map(Guardian::getSubject).toList());
        payload.put("teamIds", teamIds(player, memberships.findByPlayerIdOrderByTeamId(player.getId())));
        events.publish(assigned ? "team.assigned" : "team.unassigned", payload);
    }
    @Transactional PlayerView save(UUID id, PlayerInput input) {
        PlayerEntity e = id == null ? new PlayerEntity() : requirePlayer(id);
        if (id != null) version(e, input.version());
        UUID previousTeam = e.getTeamId();
        if (input.teamId() != null && !Objects.equals(previousTeam, input.teamId())) teamDirectory.requireTeam(input.teamId());
        if (input.teamId() != null) memberships.findByPlayerIdAndTeamId(e.getId(), input.teamId()).ifPresent(memberships::delete);
        e.setFirstName(input.firstName().trim()); e.setLastName(input.lastName().trim()); e.setBirthDate(input.birthDate());
        e.setSubject(input.subject()); e.setTeamId(input.teamId()); e.setCategory(input.category());
        e.setJerseyNumber(input.jerseyNumber()); e.setPosition(input.position()); e.setFoot(input.foot()); e.setPhotoKey(input.photoKey());
        PlayerView view = view(players.saveAndFlush(e));
        events.publish(id == null ? "player.created" : "player.updated", view);
        if (!Objects.equals(previousTeam, input.teamId())) {
            if (previousTeam != null) assignment(e, previousTeam, false);
            if (input.teamId() != null) assignment(e, input.teamId(), true);
        }
        return view;
    }
    @Transactional PlayerView preregister(PreregistrationInput input, org.springframework.security.oauth2.jwt.Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null || !Boolean.TRUE.equals(jwt.getClaim("email_verified")))
            throw new org.springframework.security.access.AccessDeniedException("A verified parent email is required");
        PlayerInput requested = input.player();
        PlayerView player = save(null, new PlayerInput(requested.firstName(), requested.lastName(), requested.birthDate(),
                null, null, requested.category(), requested.jerseyNumber(), requested.position(), requested.foot(), null, null));
        addGuardian(player.id(), new GuardianInput(access.subject(), input.guardianName(), input.relationship(), email, input.phone()));
        return player;
    }
    @Transactional PlayerView approve(UUID id) {
        PlayerEntity player = requirePlayer(id); player.setAdminApproved(true); refreshEnrollment(player);
        players.saveAndFlush(player); events.publish("player.updated", view(player)); return view(player);
    }
    void paymentReceived(UUID id, boolean received) {
        PlayerEntity player = requirePlayer(id);
        if (received) { player.setFeePaid(true); refreshEnrollment(player); }
        else if (!player.isFeePaid()) player.setEnrollmentStatus("CANCELLED");
        players.saveAndFlush(player); events.publish("player.updated", view(player));
    }
    private void refreshEnrollment(PlayerEntity player) {
        boolean account = consents.findFirstByPlayerIdAndPurposeOrderByRecordedAtDesc(player.getId(), "ACCOUNT").map(Consent::isGranted).orElse(false);
        player.setEnrollmentStatus(player.isAdminApproved() && player.isFeePaid() ? (account ? "ACTIVE" : "SUSPENDED") : "PENDING");
        boolean complete = List.of("LICENSE", "MEDICAL_CERTIFICATE", "IDENTITY").stream()
                .allMatch(type -> documents.validDocuments(player.getId(), type, LocalDate.now()) > 0);
        player.setDossierStatus(!account ? "consentement_attente" : complete ? "complet" : "documents_manquants");
    }
    @Transactional void delete(UUID id) {
        PlayerEntity player = requirePlayer(id);
        // Financial/medical histories belong to independent services and retain their own retention policy.
        players.delete(player);
        events.publish("player.deleted", Map.of("playerId", id));
    }
    Page<GuardianView> guardians(UUID id, Pageable page) { requirePlayer(id); return guardians.findByPlayerId(id, page).map(GuardianView::of); }
    @Transactional GuardianView addGuardian(UUID id, GuardianInput input) {
        requirePlayer(id);
        Guardian e = new Guardian(); e.setPlayerId(id); e.setSubject(input.subject().trim()); e.setName(input.name().trim());
        e.setRelationship(input.relationship()); e.setEmail(input.email().trim().toLowerCase(Locale.ROOT)); e.setPhone(input.phone());
        GuardianView view = GuardianView.of(guardians.saveAndFlush(e));
        events.publish("player.guardian.assigned", Map.of("guardianSubject", e.getSubject(), "playerId", id,
                "email", e.getEmail(), "guardianId", e.getId()));
        return view;
    }
    @Transactional void deleteGuardian(UUID id, UUID guardianId) {
        requirePlayer(id);
        Guardian guardian = guardians.findById(guardianId).filter(g -> g.getPlayerId().equals(id))
                .orElseThrow(() -> new NotFoundException("Guardian not found"));
        guardians.delete(guardian);
    }
    Page<ConsentView> consents(UUID id, Pageable page) { requirePlayer(id); return consents.findByPlayerId(id, page).map(ConsentView::of); }
    @Transactional ConsentView consent(UUID id, ConsentInput input) {
        PlayerEntity player = requirePlayer(id);
        boolean minor = player.getBirthDate().plusYears(18).isAfter(LocalDate.now());
        if (minor && !(permissions.role("PARENT") && guardians.existsByPlayerIdAndSubject(id, access.subject())))
            throw new org.springframework.security.access.AccessDeniedException("A registered parent must record a minor's consent");
        if (!minor && !(permissions.role("PLAYER") && (access.subject().equals(player.getSubject()) || access.isFamilyOf(id))))
            throw new org.springframework.security.access.AccessDeniedException("Adult players must record their own consent");
        Consent e = new Consent(); e.setPlayerId(id); e.setPurpose(input.purpose()); e.setGranted(input.granted());
        e.setRecordedBy(access.subject()); e.setRecordedAt(Instant.now()); e.setPolicyVersion(input.policyVersion());
        ConsentView view = ConsentView.of(consents.saveAndFlush(e));
        if (input.purpose().equals("ACCOUNT")) {
            refreshEnrollment(player);
        }
        events.publish("player.consent.changed", view);
        return view;
    }
    record TeamVideoConsent(UUID teamId, boolean allowed, long playerCount, List<UUID> missingConsentPlayerIds) {}
    TeamVideoConsent videoConsent(UUID teamId) {
        List<UUID> missing = new ArrayList<>();
        long total = 0;
        Page<PlayerEntity> page;
        int pageNumber = 0;
        do {
            page = players.findAll(memberOf(teamId), org.springframework.data.domain.PageRequest.of(pageNumber++, 100));
            for (PlayerEntity player : page) {
                total++;
                boolean video = consents.findFirstByPlayerIdAndPurposeOrderByRecordedAtDesc(player.getId(), "VIDEO_CAPTURE").map(Consent::isGranted).orElse(false);
                boolean ai = consents.findFirstByPlayerIdAndPurposeOrderByRecordedAtDesc(player.getId(), "AI_ANALYSIS").map(Consent::isGranted).orElse(false);
                if (!video || !ai) missing.add(player.getId());
            }
        } while (page.hasNext());
        return new TeamVideoConsent(teamId, total > 0 && missing.isEmpty(), total, List.copyOf(missing));
    }
    Page<DocumentView> documents(UUID id, Pageable page) { requirePlayer(id); return documents.findByPlayerId(id, page).map(DocumentView::of); }
    @Transactional DocumentView recordDocument(UUID id, DocumentInput input) {
        requirePlayer(id);
        PlayerDocument e = new PlayerDocument(); e.setPlayerId(id); e.setType(input.type()); e.setFileName(input.fileName());
        e.setStorageKey(input.storageKey()); e.setContentType(input.contentType()); e.setSizeBytes(input.sizeBytes()); e.setExpiresOn(input.expiresOn());
        e.setScanStatus("CLEAN");
        DocumentView view = DocumentView.of(documents.saveAndFlush(e));
        refreshEnrollment(requirePlayer(id));
        return view;
    }
    PlayerDocument document(UUID playerId, UUID documentId) {
        requirePlayer(playerId);
        return documents.findById(documentId).filter(d -> d.getPlayerId().equals(playerId))
                .orElseThrow(() -> new NotFoundException("Document not found"));
    }
    Page<DocumentView> expiringDocuments(LocalDate from, LocalDate to, Pageable page) {
        if (to.isBefore(from) || to.isAfter(from.plusDays(366))) throw new IllegalArgumentException("Expiration range must be between zero and 366 days");
        return documents.findByExpiresOnBetween(from, to, page).map(DocumentView::of);
    }
    Page<MeasurementView> measurements(UUID id, Pageable page) { requirePlayer(id); return measurements.findByPlayerId(id, page).map(MeasurementView::of); }
    @Transactional MeasurementView measurement(UUID id, MeasurementInput input) {
        requirePlayer(id);
        if (input.heightCm() == null && input.weightKg() == null && input.sprint30mSeconds() == null
                && input.yoYoMeters() == null && input.verticalJumpCm() == null) throw new IllegalArgumentException("At least one measurement is required");
        PhysicalMeasurement e = new PhysicalMeasurement(); e.setPlayerId(id); e.setMeasuredOn(input.measuredOn());
        e.setHeightCm(input.heightCm()); e.setWeightKg(input.weightKg()); e.setSprint30mSeconds(input.sprint30mSeconds());
        e.setYoYoMeters(input.yoYoMeters()); e.setVerticalJumpCm(input.verticalJumpCm()); e.setRecordedBy(access.subject());
        return MeasurementView.of(measurements.saveAndFlush(e));
    }
    Page<CriterionView> criteria(Pageable page) { return criteria.findAll(page).map(CriterionView::of); }
    @Transactional CriterionView criterion(UUID id, CriterionInput input) {
        EvaluationCriterion e = id == null ? new EvaluationCriterion() : criteria.findById(id).orElseThrow(() -> new NotFoundException("Criterion not found"));
        if (id != null) version(e, input.version());
        e.setName(input.name().trim()); e.setDomain(input.domain()); e.setMaximumScore(input.maximumScore()); e.setActive(input.active());
        return CriterionView.of(criteria.saveAndFlush(e));
    }
    Page<EvaluationView> evaluations(UUID id, Pageable page) { requirePlayer(id); return evaluations.findByPlayerId(id, page).map(EvaluationView::of); }
    @Transactional EvaluationView evaluation(UUID id, UUID evaluationId, EvaluationInput input) {
        requirePlayer(id);
        EvaluationCriterion criterion = criteria.findById(input.criterionId()).filter(EvaluationCriterion::isActive)
                .orElseThrow(() -> new NotFoundException("Active criterion not found"));
        if (input.score() > criterion.getMaximumScore()) throw new IllegalArgumentException("Score exceeds the criterion's maximum");
        if (input.sessionId() != null && input.matchId() != null) throw new IllegalArgumentException("Choose either a session or a match");
        PlayerEvaluation e = evaluationId == null ? new PlayerEvaluation() : requireEvaluation(id, evaluationId);
        if (evaluationId != null) version(e, input.version());
        e.setPlayerId(id); e.setCriterionId(input.criterionId()); e.setSessionId(input.sessionId()); e.setMatchId(input.matchId());
        e.setEvaluatedOn(input.evaluatedOn()); e.setScore(input.score()); e.setComments(input.comments()); e.setRecordedBy(access.subject());
        e.setValidatedBy(null);
        return EvaluationView.of(evaluations.saveAndFlush(e));
    }
    private PlayerEvaluation requireEvaluation(UUID playerId, UUID id) {
        return evaluations.findById(id).filter(e -> e.getPlayerId().equals(playerId)).orElseThrow(() -> new NotFoundException("Evaluation not found"));
    }
    @Transactional EvaluationView validateEvaluation(UUID playerId, UUID id) {
        PlayerEvaluation e = requireEvaluation(playerId, id); e.setValidatedBy(access.subject());
        return EvaluationView.of(evaluations.saveAndFlush(e));
    }
    @Transactional void deleteEvaluation(UUID playerId, UUID id) { evaluations.delete(requireEvaluation(playerId, id)); }
}
