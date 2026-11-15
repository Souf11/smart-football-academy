package com.smartfootball.training;

import com.smartfootball.common.api.ExportWriter;
import jakarta.validation.constraints.Pattern;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
class AttendanceExportController {
    private final TrainingService service;
    AttendanceExportController(TrainingService service) { this.service=service; }

    @GetMapping("/api/v1/trainings/{id}/attendance/export")
    @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL') and @trainingAccess.session(#id)")
    ResponseEntity<byte[]> export(@PathVariable UUID id,@RequestParam(defaultValue="xlsx") @Pattern(regexp="pdf|xlsx") String format) {
        var report=service.attendanceExport(id);
        List<List<String>> rows=report.attendance().stream().map(mark->List.of(
                report.session().title(),report.session().startsAt().toString(),report.session().teamId().toString(),
                mark.playerId().toString(),mark.status().name(),mark.updatedAt().toString())).toList();
        byte[] output=ExportWriter.write(format,"Training attendance - "+id,
                List.of("Session","Starts at (UTC)","Team identifier","Player identifier","Attendance","Recorded at (UTC)"),rows);
        String contentType=format.equals("pdf") ? "application/pdf" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename("attendance-"+id+"."+format).build().toString())
                .header(HttpHeaders.CACHE_CONTROL,"no-store").body(output);
    }
}
