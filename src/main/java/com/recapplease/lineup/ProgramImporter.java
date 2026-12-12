package com.recapplease.lineup;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Replaces the whole program: either both files are applied or nothing changes. */
@Service
public class ProgramImporter {

    public record Imported(int stages, int slots) {
    }

    private final StageRepository stages;
    private final SlotRepository slots;
    private final SongRepository songs;

    ProgramImporter(StageRepository stages, SlotRepository slots, SongRepository songs) {
        this.stages = stages;
        this.slots = slots;
        this.songs = songs;
    }

    @Transactional
    public Imported replace(byte[] stagesCsv, byte[] slotsCsv) {
        // Validate everything before the first change
        ProgramCsv.Program program = ProgramCsv.parse(stagesCsv, slotsCsv);
        // They belong to the old sets: setlists.csv is imported again after a new program
        songs.deleteAllInBatch();
        slots.deleteAllInBatch();
        stages.deleteAllInBatch();
        stages.saveAll(program.stages());
        slots.saveAll(program.slots());
        return new Imported(program.stages().size(), program.slots().size());
    }
}
