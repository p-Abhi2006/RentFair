package com.rentfair.exception;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyTestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Unhandled Exception returns 500 with generic message and hides internal details")
    void unhandledExceptionSanitizesMessage() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status", is(500)))
                .andExpect(jsonPath("$.error", is("INTERNAL_ERROR")))
                .andExpect(jsonPath("$.message", is("An unexpected internal server error occurred.")))
                .andExpect(jsonPath("$.message", not(containsString("jdbc:"))))
                .andExpect(jsonPath("$.message", not(containsString("InternalSecretToken"))));
    }

    @Test
    @DisplayName("SerpApiNetworkException returns 502 with generic message and hides upstream exception details")
    void serpApiNetworkExceptionSanitizesMessage() throws Exception {
        mockMvc.perform(get("/test/upstream"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status", is(502)))
                .andExpect(jsonPath("$.error", is("UPSTREAM_SERVICE_ERROR")))
                .andExpect(jsonPath("$.message", is("Failed to retrieve rental data from the upstream search provider.")))
                .andExpect(jsonPath("$.message", not(containsString("serpapi.com"))))
                .andExpect(jsonPath("$.message", not(containsString("internal-socket"))));
    }

    @Test
    @DisplayName("Malformed JSON request body returns 400 MALFORMED_REQUEST instead of 500")
    void malformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("MALFORMED_REQUEST")));
    }

    @Test
    @DisplayName("Type mismatch and missing request parameter return 400 INVALID_PARAMETERS instead of 500")
    void typeMismatchAndMissingParamReturnBadRequest() throws Exception {
        mockMvc.perform(get("/test/typed").param("bhk", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("INVALID_PARAMETERS")))
                .andExpect(jsonPath("$.message", containsString("bhk")));

        mockMvc.perform(get("/test/typed"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("INVALID_PARAMETERS")))
                .andExpect(jsonPath("$.message", containsString("bhk")));
    }

    @Test
    @DisplayName("Bean validation and ConstraintViolationException return 400 VALIDATION_FAILED")
    void validationErrorsReturnBadRequest() throws Exception {
        mockMvc.perform(post("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        mockMvc.perform(get("/test/constraint-violation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));
    }

    @Test
    @DisplayName("DataIntegrityViolationException classifies client constraints cleanly without leaking SQL")
    void dataIntegrityViolationHandledSafely() throws Exception {
        mockMvc.perform(get("/test/db-too-long"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("INVALID_PARAMETERS")))
                .andExpect(jsonPath("$.message", not(containsString("search_queries"))));

        mockMvc.perform(get("/test/db-duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.error", is("DATA_CONFLICT")));

        mockMvc.perform(get("/test/db-unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status", is(500)))
                .andExpect(jsonPath("$.error", is("INTERNAL_ERROR")))
                .andExpect(jsonPath("$.message", is("An unexpected internal server error occurred.")));
    }

    record DummyBody(@NotBlank String name) {
    }

    @RestController
    @RequestMapping("/test")
    static class DummyTestController {

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("Connection failed for jdbc:postgresql://secret/db InternalSecretToken");
        }

        @GetMapping("/upstream")
        String upstream() {
            throw new SerpApiNetworkException("Connection refused to https://serpapi.com internal-socket:443");
        }

        @PostMapping("/body")
        String body(@Valid @RequestBody DummyBody body) {
            return body.name();
        }

        @GetMapping("/typed")
        String typed(@RequestParam Integer bhk) {
            return String.valueOf(bhk);
        }

        @GetMapping("/constraint-violation")
        String constraintViolation() {
            throw new ConstraintViolationException("Constraint check failed", Set.of());
        }

        @GetMapping("/db-too-long")
        String dbTooLong() {
            throw new DataIntegrityViolationException(
                    "ERROR: value too long for column search_queries.location",
                    new SQLException("value too long", "22001")
            );
        }

        @GetMapping("/db-duplicate")
        String dbDuplicate() {
            throw new DataIntegrityViolationException(
                    "duplicate key violates unique constraint",
                    new SQLException("duplicate key", "23505")
            );
        }

        @GetMapping("/db-unexpected")
        String dbUnexpected() {
            throw new DataIntegrityViolationException(
                    "unexpected storage engine corruption in table search_queries",
                    new RuntimeException("internal storage failure")
            );
        }
    }
}
