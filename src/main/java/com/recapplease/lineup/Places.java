package com.recapplease.lineup;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** The places on the festival map, one at a time, as the map editor in /admin changes them (M1). */
@Service
public class Places {

    private final StageRepository stages;
    private final SlotRepository slots;

    Places(StageRepository stages, SlotRepository slots) {
        this.stages = stages;
        this.slots = slots;
    }

    /** Every place, the inactive ones too. */
    @Transactional(readOnly = true)
    public List<StageView> all() {
        return stages.findAll(Sort.by("id")).stream().map(StageView::of).toList();
    }

    @Transactional
    public StageView create(PlaceRequest place) {
        place.check();
        requireFreeName(place.name(), null);
        Stage stage = new Stage(place.name().strip(), place.type(), place.lat(), place.lng(), place.radiusMeters(), null);
        stage.update(place);
        return StageView.of(stages.save(stage));
    }

    /** Sets keep their stage through a rename: they point to its id. */
    @Transactional
    public StageView update(long id, PlaceRequest place) {
        place.check();
        Stage stage = find(id);
        requireFreeName(place.name(), id);
        if (stage.getType() == StageType.STAGE && place.type() != StageType.STAGE) {
            requireNoSets(stage, "can't stop being a stage");
        }
        stage.update(place);
        return StageView.of(stage);
    }

    @Transactional
    public void delete(long id) {
        Stage stage = find(id);
        requireNoSets(stage, "can't be deleted");
        stages.delete(stage);
    }

    /** stages.csv with the optional columns: imported again with POST /api/admin/program, it gives the same places. */
    @Transactional(readOnly = true)
    public String exportCsv() {
        return ProgramCsv.stagesCsv(stages.findAll(Sort.by("id")));
    }

    private Stage find(long id) {
        return stages.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No place with id " + id));
    }

    private void requireFreeName(String name, Long except) {
        String wanted = name.strip();
        boolean taken = stages.findAll().stream()
                .anyMatch(s -> s.getName().equalsIgnoreCase(wanted) && !s.getId().equals(except));
        if (taken) {
            throw PlaceRequest.bad("There is already a place called '" + wanted + "'");
        }
    }

    private void requireNoSets(Stage stage, String what) {
        long sets = slots.countByStageId(stage.getId());
        if (sets > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    stage.getName() + " has " + sets + (sets == 1 ? " set" : " sets") + " in the program: it " + what);
        }
    }
}
