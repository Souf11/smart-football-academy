package com.smartfootball.player;

import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import static com.smartfootball.player.PlayerDtos.*;

@RestController @RequestMapping("/api/v1/players/{id}/documents") @Validated
class DocumentController {
    private final PlayerService players;
    private final DocumentStorage storage;
    DocumentController(PlayerService players, DocumentStorage storage) { this.players = players; this.storage = storage; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@playerAccess.canReadDocuments(#id)")
    DocumentView upload(@PathVariable UUID id,
                        @RequestParam @Pattern(regexp = "LICENSE|MEDICAL_CERTIFICATE|IDENTITY|OTHER") String type,
                        @RequestParam(required = false) LocalDate expiresOn, @RequestPart MultipartFile file) {
        players.get(id);
        DocumentInput uploaded = storage.upload(id, type, expiresOn, file);
        try { return players.recordDocument(id, uploaded); }
        catch (RuntimeException ex) {
            try { storage.remove(uploaded.storageKey()); } catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
    }
    @GetMapping("/{documentId}/download") @PreAuthorize("@playerAccess.canReadDocuments(#id)")
    Map<String, Object> download(@PathVariable UUID id, @PathVariable UUID documentId) {
        return Map.of("url", storage.download(players.document(id, documentId)), "expiresInSeconds", 300);
    }
}
