package io.github.jeremybcook.health.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.jeremybcook.health.weight.WeightService;
import org.junit.jupiter.api.Test;

class SyncCoordinatorTest {
    @Test
    void refusesOverlappingJobs() throws Exception {
        SyncLock lock = mock(SyncLock.class);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            started.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Test timed out.");
            return null;
        }).when(lock).run(any());
        SyncCoordinator coordinator = new SyncCoordinator(mock(WeightService.class), lock, mock(SyncMetadataRepository.class),
            "synthetic", "America/Los_Angeles", "2020-01-01", true);
        try {
            assertThat(coordinator.start()).isTrue();
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(coordinator.state().running()).isTrue();
            assertThat(coordinator.start()).isFalse();
        } finally {
            release.countDown();
            coordinator.shutdown();
        }
    }
}
