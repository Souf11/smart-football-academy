package com.smartfootball.player;

import com.smartfootball.common.api.ExportWriter;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
class PlayerExportController {
    private final PlayerService players;
    PlayerExportController(PlayerService players) { this.players = players; }
    @GetMapping("/api/v1/players/export") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH')")
    ResponseEntity<byte[]> export(@RequestParam(defaultValue = "xlsx") String format, @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) String category, @RequestParam(required = false) String query) {
        List<List<String>> rows = new ArrayList<>(); Page<PlayerDtos.PlayerView> page; int number = 0;
        do {
            page = players.list(teamId, category, query, PageRequest.of(number++, 200, Sort.by("lastName", "firstName")));
            for (var p : page) rows.add(List.of(p.id().toString(), p.firstName() + " " + p.lastName(), p.category(), p.position(), p.foot(), p.enrollmentStatus()));
            if (rows.size() > 5000) throw new IllegalArgumentException("Narrow the export to at most 5,000 players.");
        } while (page.hasNext());
        byte[] output = ExportWriter.write(format, "Academy players", List.of("Identifier", "Name", "Category", "Position", "Preferred foot", "Enrollment"), rows);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=players." + format)
                .contentType(MediaType.parseMediaType(format.equals("pdf") ? "application/pdf" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(output);
    }
}
