package io.github.jeremybcook.health.sync;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import io.github.jeremybcook.health.HealthApplication;
import io.github.jeremybcook.health.weight.WeightService;

public class GarminWeightSyncApplication {
    /** Runs the explicitly requested Garmin dry run or import without starting the web server. */
    public static void main(String[] args) throws Exception {
        if (args.length != 1 || (!args[0].equals("--dry-run") && !args[0].equals("--import"))) {
            throw new IllegalArgumentException("Specify --dry-run or --import.");
        }
        
        String apiKey = System.getenv("GARMIN_PERSONAL_API_KEY");

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Set GARMIN_PERSONAL_API_KEY.");
        }

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
                .web(WebApplicationType.NONE).run()) {

            ZoneId    zone      = ZoneId.of(
                context.getEnvironment().getProperty("health.garmin.zone", "America/Los_Angeles"));
            LocalDate firstDate = LocalDate.parse(
                context.getEnvironment().getProperty("health.garmin.first-date", "2020-01-01"));

            context.getBean(SyncLock.class).run(() -> {
                if (args[0].equals("--import")) context.getBean(SyncMetadataRepository.class).lastSuccess();
                GarminWeightSync sync = GarminWeightSync.connect(
                    context.getBean(WeightService.class), zone, firstDate, apiKey);
                int count = sync.run(args[0].equals("--dry-run"));
                System.out.println((args[0].equals("--dry-run") ? "Would insert " : "Inserted ")
                    + count + " new weight records.");
            });
        }
    }
}
