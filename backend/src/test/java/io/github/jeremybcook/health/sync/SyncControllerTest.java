package io.github.jeremybcook.health.sync;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Optional;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SyncControllerTest {
    @Test
    void requiresAllowedOriginAndTokenAndRejectsConcurrentStarts() throws Exception {
        SyncCoordinator coordinator = mock(SyncCoordinator.class);
        SyncMetadataRepository metadata = mock(SyncMetadataRepository.class);
        when(coordinator.enabled()).thenReturn(true);
        when(coordinator.state()).thenReturn(new SyncCoordinator.State(false, null, null));
        when(metadata.lastSuccess()).thenReturn(Optional.of(Instant.parse("2026-01-02T03:04:05Z")));
        when(coordinator.start()).thenReturn(true, false);
        SyncController controller = new SyncController(coordinator, metadata, "http://localhost:5173");
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        String token = controller.status("http://localhost:5173").getBody().token();

        mvc.perform(get("/api/sync").header("Origin", "http://localhost:5173"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.running").value(false))
            .andExpect(jsonPath("$.lastSuccess").value("2026-01-02T03:04:05Z"))
            .andExpect(jsonPath("$.token").value(token));
        mvc.perform(get("/api/sync").header("Origin", "http://evil.example"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/sync").header("Origin", "http://evil.example").header("X-Sync-Token", token))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/sync").header("X-Sync-Token", token))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/sync").header("Origin", "http://localhost:5173").header("X-Sync-Token", "wrong"))
            .andExpect(status().isForbidden());
        verify(coordinator, never()).start();
        mvc.perform(post("/api/sync").header("Origin", "http://localhost:5173").header("X-Sync-Token", token))
            .andExpect(status().isAccepted());
        mvc.perform(post("/api/sync").header("Origin", "http://localhost:5173").header("X-Sync-Token", token))
            .andExpect(status().isConflict());
    }

    @Test
    void refusesSyncUnlessExplicitlyEnabled() throws Exception {
        SyncCoordinator coordinator = mock(SyncCoordinator.class);
        SyncMetadataRepository metadata = mock(SyncMetadataRepository.class);
        when(coordinator.state()).thenReturn(new SyncCoordinator.State(false, null, null));
        when(metadata.lastSuccess()).thenReturn(Optional.empty());
        SyncController controller = new SyncController(coordinator, metadata, "http://localhost:5173");
        String token = controller.status("http://localhost:5173").getBody().token();
        MockMvcBuilders.standaloneSetup(controller).build()
            .perform(post("/api/sync").header("Origin", "http://localhost:5173").header("X-Sync-Token", token))
            .andExpect(status().isForbidden());
        verify(coordinator, never()).start();
    }
}
