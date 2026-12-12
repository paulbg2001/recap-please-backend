package com.recapplease.matching;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.SlotRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class MatchController {

    /** Fans pick about 20 photos; this only stops oversized requests. */
    static final int MAX_PHOTOS = 200;

    private final SlotRepository slots;
    private final FestivalProperties festival;

    MatchController(SlotRepository slots, FestivalProperties festival) {
        this.slots = slots;
        this.festival = festival;
    }

    record MatchRequest(@NotNull @Size(max = MAX_PHOTOS) List<@NotNull @Valid PhotoPoint> photos) {
    }

    @PostMapping("/match")
    MatchResult match(@RequestBody @Valid MatchRequest request) {
        return new PhotoMatcher(slots.findAll(), festival.zone()).match(request.photos());
    }
}
