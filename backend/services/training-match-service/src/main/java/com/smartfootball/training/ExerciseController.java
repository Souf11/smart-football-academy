package com.smartfootball.training;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import static com.smartfootball.training.TrainingDtos.*;

@RestController
@RequestMapping("/api/v1/exercises")
class ExerciseController {
    private final TrainingService service;
    ExerciseController(TrainingService service) { this.service=service; }
    @GetMapping @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL')")
    Page<DrillView> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.exercises(page,size); }
    @PostMapping @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH')")
    ResponseEntity<DrillView> create(@Valid @RequestBody DrillRequest request) { DrillView d=service.exercise(request); return ResponseEntity.created(URI.create("/api/v1/exercises/"+d.id())).body(d); }
}
