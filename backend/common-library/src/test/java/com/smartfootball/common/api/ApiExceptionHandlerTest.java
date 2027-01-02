package com.smartfootball.common.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.core.TypeInformation;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import java.net.URI;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiExceptionHandlerTest {
    record Payload(@NotBlank String name) {}

    @RestController
    static class Probe {
        @GetMapping("/missing") String missing() { throw new NotFoundException("Nothing here"); }
        @GetMapping("/sort") String sort() { throw new PropertyReferenceException("nope", TypeInformation.of(String.class), List.of()); }
        @GetMapping("/large") String large() { throw new MaxUploadSizeExceededException(1); }
        @GetMapping("/ok") List<String> ok() { return List.of("untouched"); }
        @GetMapping("/conflict") String conflict() { throw new ConflictException("Already enrolled"); }
        @GetMapping("/stale") String stale() { throw new OptimisticLockingFailureException("stale version"); }
        @GetMapping("/integrity") String integrity() { throw new DataIntegrityViolationException("foreign key"); }
        @GetMapping("/forbidden") String forbidden() { throw new AccessDeniedException("denied"); }
        @GetMapping("/bad-argument") String badArgument() { throw new IllegalArgumentException("Invalid period"); }
        @PostMapping("/validate") String validate(@Valid @RequestBody Payload payload) { return payload.name(); }
        @GetMapping("/typed") ProblemDetail typed() {
            var detail = ProblemDetail.forStatus(HttpStatus.CONFLICT);
            detail.setType(URI.create("urn:sfa:conflict")); detail.setInstance(URI.create("/original"));
            return detail;
        }
    }
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Probe()).setControllerAdvice(new ApiExceptionHandler()).build();

    @Test void fillsTheTypeAndInstanceOfEveryProblem() throws Exception {
        mvc.perform(get("/missing")).andExpect(status().isNotFound()).andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.instance").value("/missing")).andExpect(jsonPath("$.detail").value("Nothing here"));
        mvc.perform(get("/large")).andExpect(status().is(413)).andExpect(jsonPath("$.instance").value("/large"));
    }
    @Test void keepsValuesThatAreAlreadySetAndOrdinaryBodies() throws Exception {
        mvc.perform(get("/typed")).andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("urn:sfa:conflict"))
                .andExpect(jsonPath("$.instance").value("/original"));
        mvc.perform(get("/ok")).andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("untouched"));
    }
    @Test void reportsAnUnknownSortPropertyAsABadRequest() throws Exception {
        mvc.perform(get("/sort")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Unknown sort property."));
    }
    @Test void translatesConflictAndIntegrityFailuresWithoutLeakingDatabaseDetails() throws Exception {
        mvc.perform(get("/conflict")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.instance").value("/conflict"))
                .andExpect(jsonPath("$.detail").value("Already enrolled"));
        mvc.perform(get("/stale")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The record changed. Reload and retry with its current version."));
        mvc.perform(get("/integrity")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This operation conflicts with an existing record or reference."));
    }
    @Test void exposesFieldErrorsForInvalidBodiesAndMapsSecurityErrors() throws Exception {
        mvc.perform(post("/validate").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("One or more fields are invalid."))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        mvc.perform(get("/forbidden")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You do not have access to this resource."));
        mvc.perform(get("/bad-argument")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid period"));
        mvc.perform(post("/validate").contentType(MediaType.APPLICATION_JSON).content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Malformed JSON, date, identifier or query parameter."));
    }
}
