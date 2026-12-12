package com.recapplease.lineup;

import java.time.LocalDateTime;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds a placeholder lineup on an empty database. Artist names, stage positions
 * and dates are made up for testing; replace them with the real program.
 */
@Component
class LineupSeeder implements CommandLineRunner {

    private final StageRepository stages;
    private final SlotRepository slots;

    LineupSeeder(StageRepository stages, SlotRepository slots) {
        this.stages = stages;
        this.slots = slots;
    }

    @Override
    public void run(String... args) {
        if (stages.count() > 0) {
            return;
        }
        // Around Costinești, ~250 m apart (approximate, test only)
        Stage main = stages.save(new Stage("Main Stage", 43.9505, 28.6365, 120));
        Stage beach = stages.save(new Stage("Beach Stage", 43.9483, 28.6385, 100));
        Stage club = stages.save(new Stage("Club Stage", 43.9520, 28.6340, 80));

        LocalDateTime day1 = LocalDateTime.of(2026, 7, 8, 0, 0);
        slots.save(new Slot("Artist Test A", main, day1.withHour(21), day1.withHour(22)));
        slots.save(new Slot("Artist Test B", main, day1.withHour(22).withMinute(30), day1.plusDays(1).withHour(0)));
        slots.save(new Slot("Artist Test C", beach, day1.withHour(21).withMinute(30), day1.withHour(23)));
        // After midnight still belongs to festival day 1
        slots.save(new Slot("Artist Test D", club, day1.plusDays(1).withHour(0), day1.plusDays(1).withHour(2)));
    }
}
