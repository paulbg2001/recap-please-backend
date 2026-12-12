package com.recapplease.lineup;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class LineupController {

    private final StageRepository stages;
    private final SlotRepository slots;
    private final Setlists setlists;

    LineupController(StageRepository stages, SlotRepository slots, Setlists setlists) {
        this.stages = stages;
        this.slots = slots;
        this.setlists = setlists;
    }

    /** Places fans may see: the inactive ones stay in /admin only. */
    @GetMapping("/stages")
    List<StageView> stages() {
        return stages.findAll(Sort.by("id")).stream().filter(Stage::isActive).map(StageView::of).toList();
    }

    @GetMapping("/setlists")
    List<Setlists.Setlist> setlists() {
        return setlists.all();
    }

    @GetMapping("/lineup")
    List<SlotView> lineup() {
        return slots.findAll(Sort.by("startsAt", "id")).stream().map(SlotView::of).toList();
    }
}
