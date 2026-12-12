package com.recapplease.lineup;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Loads the program shipped in resources into an empty database. Runs before the web server
 * accepts requests, so the first visitor never sees an empty program.
 */
@Component
class ProgramSeeder implements SmartInitializingSingleton {

    private final StageRepository stages;
    private final ProgramImporter importer;

    ProgramSeeder(StageRepository stages, ProgramImporter importer) {
        this.stages = stages;
        this.importer = importer;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (stages.count() > 0) {
            return;
        }
        try {
            importer.replace(
                    new ClassPathResource("data/stages.csv").getContentAsByteArray(),
                    new ClassPathResource("data/slots.csv").getContentAsByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
