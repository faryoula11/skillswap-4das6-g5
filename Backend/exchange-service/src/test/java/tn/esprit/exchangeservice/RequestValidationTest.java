package tn.esprit.exchangeservice;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tn.esprit.exchangeservice.Controllers.ExchangeController;
import tn.esprit.exchangeservice.Controllers.TrainingSessionController;
import tn.esprit.exchangeservice.Exceptions.GlobalExceptionHandler;
import tn.esprit.exchangeservice.dto.ScheduleSessionRequest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RequestValidationTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new ExchangeController(null), new TrainingSessionController(null))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void rejectsInvalidExchangeBeforeCallingService() throws Exception {
        mvc.perform(post("/api/exchanges").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"receiverKeycloakId":" ","skillId":0}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.receiverKeycloakId").exists())
                .andExpect(jsonPath("$.errors.skillId").exists())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void rejectsInvalidSession() throws Exception {
        mvc.perform(post("/api/training-sessions").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"durationMinutes":0,"scheduledAt":"2000-01-01T12:00:00"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.exchangeId").exists())
                .andExpect(jsonPath("$.errors.durationMinutes").exists())
                .andExpect(jsonPath("$.errors.scheduledAt").exists());
    }

    @Test
    void reschedulingDoesNotRequireExchangeId() {
        var request = new ScheduleSessionRequest();
        request.setScheduledAt(LocalDateTime.now().plusDays(1));
        request.setDurationMinutes(30);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(request).isEmpty());
            assertEquals(1, validator.validate(request, ScheduleSessionRequest.Creation.class).size());
        }
    }

    @Test
    void malformedJsonDoesNotExposeParserDetails() throws Exception {
        mvc.perform(post("/api/exchanges").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Missing or invalid JSON request body"));
    }
}
