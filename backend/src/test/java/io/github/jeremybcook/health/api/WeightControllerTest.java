package io.github.jeremybcook.health.api;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.github.jeremybcook.health.weight.Weight;
import io.github.jeremybcook.health.weight.WeightService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class WeightControllerTest {
    private WeightService weights;
    private MockMvc       mvc;

    @BeforeEach
    void setUp() {
        weights = org.mockito.Mockito.mock(WeightService.class);
        mvc     = MockMvcBuilders.standaloneSetup(new WeightController(weights)).build();
    }

    /*-----------------------------------------------------------------------*/
    // Endpoint tests
    /*-----------------------------------------------------------------------*/

    @Test
    void returnsLatestWeight() throws Exception {
        when(weights.findLatest()).thenReturn(Optional.of(weight(42, 1700000000000L)));

        mvc.perform(get("/api/weights/latest"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.samplePk").value(42))
            .andExpect(jsonPath("$.timestampGmt").value(1700000000000L))
            .andExpect(jsonPath("$.weightGrams").value(81000));
    }

    @Test
    void returnsNotFoundWhenNoWeightsExist() throws Exception {
        when(weights.findLatest()).thenReturn(Optional.empty());

        mvc.perform(get("/api/weights/latest"))
            .andExpect(status().isNotFound());
    }

    @Test
    void returnsWeightsForInclusiveStartAndExclusiveEndInstants() throws Exception {
        Instant from = Instant.parse("2024-01-01T00:00:00Z");
        Instant to   = Instant.parse("2024-02-01T00:00:00Z");
        when(weights.findByTimestampRange(from.toEpochMilli(), to.toEpochMilli()))
            .thenReturn(List.of(weight(42, from.toEpochMilli())));

        mvc.perform(get("/api/weights")
                .param("from", from.toString())
                .param("to", to.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].samplePk").value(42));

        verify(weights).findByTimestampRange(from.toEpochMilli(), to.toEpochMilli());
    }

    @Test
    void rejectsInvalidRangeAndMissingParameters() throws Exception {
        mvc.perform(get("/api/weights")
                .param("from", "2024-02-01T00:00:00Z")
                .param("to", "2024-01-01T00:00:00Z"))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/weights")
                .param("from", "not-an-instant")
                .param("to", "2024-02-01T00:00:00Z"))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/weights")
                .param("from", "2024-01-01T00:00:00.000000001Z")
                .param("to", "2024-02-01T00:00:00Z"))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/weights")
                .param("from", "2024-01-01T00:00:00Z"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(weights);
    }

    private static Weight weight(long samplePk, long timestampGmt) {
        return new Weight(samplePk, timestampGmt, null, 81000, null, null, null, null,
            null, null, null, null, null);
    }
}
