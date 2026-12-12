package com.recapplease.lineup;

import java.io.IOException;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Loads the program shipped in resources into an empty database. */
@Component
class ProgramSeeder implements CommandLineRunner {

    private final StageRepository stages;
    private final ProgramImporter importer;

    ProgramSeeder(StageRepository stages, ProgramImporter importer) {
        this.stages = stages;
        this.importer = importer;
    }

    @Override
    public void run(String... args) throws IOException {
        if (stages.count() > 0) {
            return;
        }
        importer.replace(
                new ClassPathResource("data/stages.csv").getContentAsByteArray(),
                new ClassPathResource("data/slots.csv").getContentAsByteArray());
    }
}
