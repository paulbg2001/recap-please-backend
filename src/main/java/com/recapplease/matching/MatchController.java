package com.recapplease.matching;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotRepository;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class MatchController {

    private final StageRepository stages;
    private final SlotRepository slots;

    MatchController(StageRepository stages, SlotRepository slots) {
        this.stages = stages;
        this.slots = slots;
    }

    @GetMapping("/lineup")
    List<SlotView> lineup() {
        return slots.findAll().stream().map(SlotView::of).toList();
    }

    @PostMapping("/match")
    MatchResult match(@RequestBody List<PhotoPoint> photos) {
        return new PhotoMatcher(slots.findAll()).match(photos);
    }

    record TestStageRequest(@NotNull Double lat, @NotNull Double lng, @NotNull LocalDateTime takenAt) {
    }

    /**
     * Prototype helper: turns the spot where a photo was taken into a stage with a set
     * playing around that time, so GPS matching can be tested with photos taken anywhere.
     */
    @PostMapping("/test-stages")
    @Transactional
    SlotView createTestStage(@RequestBody @Valid TestStageRequest request) {
        long n = stages.count() + 1;
        Stage stage = stages.save(new Stage("Scena test " + n, request.lat(), request.lng(), 100));
        Slot slot = slots.save(new Slot("Artist din poza " + n, stage,
                request.takenAt().minusHours(1), request.takenAt().plusHours(1)));
        return SlotView.of(slot);
    }
}
