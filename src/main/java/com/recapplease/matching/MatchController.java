package com.recapplease.matching;

import com.recapplease.lineup.SlotRepository;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class MatchController {

    private final SlotRepository slots;

    MatchController(SlotRepository slots) {
        this.slots = slots;
    }

    @PostMapping("/match")
    MatchResult match(@RequestBody List<PhotoPoint> photos) {
        return new PhotoMatcher(slots.findAll()).match(photos);
    }
}
