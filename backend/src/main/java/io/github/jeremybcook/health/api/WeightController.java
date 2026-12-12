package io.github.jeremybcook.health.api;

import java.time.Instant;
import java.util.List;

import io.github.jeremybcook.health.weight.Weight;
import io.github.jeremybcook.health.weight.WeightService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/weights")
public class WeightController {
    private final WeightService weights;

    public WeightController(WeightService weights) {
        this.weights = weights;
    }

    /*-----------------------------------------------------------------------*/
    // Reads
    /*-----------------------------------------------------------------------*/

    /** Returns the newest stored measurement, or 404 if there are no weights. */
    @GetMapping("/latest")
    public ResponseEntity<Weight> getLatest() {
        return weights.findLatest()
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Returns measurements between ISO-8601 instants; from is inclusive and to is exclusive. */
    @GetMapping
    public List<Weight> getByTimestampRange(
        @RequestParam Instant from,
        @RequestParam Instant to
    ) {
        if (!from.isBefore(to)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "The 'from' timestamp must be before 'to'."
            );
        }

        return weights.findByTimestampRange(toEpochMilli(from), toEpochMilli(to));
    }

    private static long toEpochMilli(Instant timestamp) {
        if (timestamp.getNano() % 1_000_000 != 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Timestamps must have millisecond precision."
            );
        }

        try {
            return timestamp.toEpochMilli();
        } catch (ArithmeticException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timestamp is out of range.", e);
        }
    }
}
