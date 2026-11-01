package com.smartfootball.medical;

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
class MedicalService {
    private final MedicalRepository repository;
    private final PlayerDirectory players;

    MedicalService(MedicalRepository repository, PlayerDirectory players) {
        this.repository = repository;
        this.players = players;
    }

    PageResponse<MedicalRecordResponse> list(UUID playerId, UUID teamId, int page, int size, Jwt jwt) {
        requireRead(Actor.from(jwt), playerId, teamId);
        PageBounds.validate(page, size);
        return PageResponse.from(repository.findByPlayerIdAndTeamId(playerId, teamId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "recordedOn", "id")))
                .map(MedicalRecordResponse::from));
    }

    MedicalRecordResponse get(UUID id, Jwt jwt) {
        MedicalRecord record = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Medical record not found"));
        requireRead(Actor.from(jwt), record.playerId, record.teamId);
        return MedicalRecordResponse.from(record);
    }

    @Transactional
    MedicalRecordResponse create(CreateMedicalRecord request, Jwt jwt) {
        Actor actor = Actor.from(jwt);
        if (!medicalStaff(actor, request.teamId())) {
            throw new AccessDeniedException("Only assigned medical staff may create medical records");
        }
        players.requirePlayer(request.playerId(), request.teamId(), jwt);
        return MedicalRecordResponse.from(repository.save(new MedicalRecord(request)));
    }

    private void requireRead(Actor actor, UUID playerId, UUID teamId) {
        boolean family = (actor.roles().contains("PLAYER") || actor.roles().contains("PARENT"))
                && actor.playerIds().contains(playerId);
        if (!medicalStaff(actor, teamId) && !family) {
            throw new AccessDeniedException("Access to this medical record is not permitted");
        }
    }

    private boolean medicalStaff(Actor actor, UUID teamId) {
        return actor.roles().contains("MEDICAL_STAFF") && actor.teamIds().contains(teamId);
    }
}
