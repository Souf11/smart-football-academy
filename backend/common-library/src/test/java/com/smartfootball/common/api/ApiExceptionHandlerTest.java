package com.smartfootball.common.api;

import org.junit.jupiter.api.Test;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.core.TypeInformation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import java.net.URI;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiExceptionHandlerTest {
    @RestController
    static class Probe {
        @GetMapping("/missing") String missing() { throw new NotFoundException("Nothing here"); }
        @GetMapping("/sort") String sort() { throw new PropertyReferenceException("nope", TypeInformation.of(String.class), List.of()); }
        @GetMapping("/large") String large() { throw new MaxUploadSizeExceededException(1); }
        @GetMapping("/ok") List<String> ok() { return List.of("untouched"); }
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
}
