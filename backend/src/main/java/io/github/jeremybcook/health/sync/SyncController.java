package io.github.jeremybcook.health.sync;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/sync")
public class SyncController {
    private final SyncCoordinator        coordinator;
    private final SyncMetadataRepository metadata;
    private final String                 origin;
    private final String                 token;

    public record Status(boolean enabled, boolean running, Instant lastSuccess, Integer inserted, String error, String token) {}

    public SyncController(SyncCoordinator coordinator, SyncMetadataRepository metadata,
        @Value("${health.frontend.origin:http://localhost:5173}") String origin) {
        this.coordinator = coordinator;
        this.metadata    = metadata;
        this.origin      = origin;
        byte[] bytes     = new byte[32];

        new SecureRandom().nextBytes(bytes);
        
        this.token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @GetMapping
    public ResponseEntity<Status> status(@RequestHeader(value = "Origin", required = false) String requestOrigin) {
        if (requestOrigin != null) requireOrigin(requestOrigin);
        SyncCoordinator.State state = coordinator.state();

        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
            new Status(
                coordinator.enabled(),
                state.running(),
                metadata.lastSuccess().orElse(null),
                state.inserted(),
                state.error(),
                token));
    }

    @PostMapping
    public ResponseEntity<Void> start(
        @RequestHeader(value = "Origin", required = false) String requestOrigin,
        @RequestHeader(value = "X-Sync-Token", required = false) String requestToken
    ) {
        requireOrigin(requestOrigin);
        if (requestToken == null || !MessageDigest.isEqual(
            token.getBytes(StandardCharsets.UTF_8), requestToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid sync token.");
        }

        if (!coordinator.enabled()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Web sync is disabled.");
        if (!coordinator.start())   throw new ResponseStatusException(HttpStatus.CONFLICT , "Sync already running.");
        
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }

    private void requireOrigin(String requestOrigin) {
        if (!origin.equals(requestOrigin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid origin.");
    }
}
