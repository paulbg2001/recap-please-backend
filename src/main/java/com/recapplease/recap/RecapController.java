package com.recapplease.recap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recaps")
class RecapController {

    private final RecapService recaps;

    RecapController(RecapService recaps) {
        this.recaps = recaps;
    }

    record EventRequest(@NotNull RecapEventType type) {
    }

    @PostMapping
    Recap create(@RequestBody @Valid CreateRecapRequest request, Principal user) {
        return recaps.create(request, user.getName());
    }

    /** The same body as for a new recap, with one more choice. */
    @PutMapping("/{id}")
    Recap update(@PathVariable String id, @RequestBody @Valid CreateRecapRequest request, Principal user) {
        return recaps.update(id, request, user.getName());
    }

    /** distance: km on foot in one festival is at most some tens. */
    record StatsRequest(@DecimalMin("0") @DecimalMax("1") Double lateNight,
            @DecimalMin("0") @DecimalMax("1") Double headliners,
            @DecimalMin("0") @DecimalMax("1") Double frontRow,
            @DecimalMin("0") @DecimalMax("500") Double distance) {
    }

    /** Percentiles among all fans; null where fewer than the anonymity threshold can be compared. */
    @PutMapping("/{id}/stats")
    RecapStats.Values rank(@PathVariable String id, @RequestBody @Valid StatsRequest stats, Principal user) {
        return recaps.rank(id, user.getName(),
                new RecapStats.Values(stats.lateNight(), stats.headliners(), stats.frontRow(), stats.distance()));
    }

    /** The other fan with the most sets in common, anonymous. Only for the owner. */
    @GetMapping("/{id}/twin")
    Twins.Search twin(@PathVariable String id, Principal user) {
        return recaps.twin(id, user.getName());
    }

    record WaveRequest(@NotBlank String anonId) {
    }

    /** Says hi to the twin, who sees it on their next visit. */
    @PostMapping("/{id}/twin/wave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void wave(@PathVariable String id, @RequestBody @Valid WaveRequest request, Principal user) {
        recaps.wave(id, user.getName(), request.anonId());
    }

    /** The fan's own recaps, for My Profile. "mine" is never an id: those have 8 characters. */
    @GetMapping("/mine")
    List<RecapSnapshot> history(Principal user) {
        return recaps.history(user.getName());
    }

    @PutMapping("/{id}/card")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void card(@PathVariable String id, @RequestBody @Valid FestivalCard card, Principal user) {
        recaps.saveCard(id, user.getName(), card);
    }

    /** The saved JSON as it is. */
    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    String get(@PathVariable String id, Principal user) {
        return recaps.payload(id, user.getName());
    }

    record Ownership(boolean mine) {
    }

    /** A shared recap opens for anyone: only its owner may keep it in their profile. */
    @GetMapping("/{id}/mine")
    Ownership mine(@PathVariable String id, Principal user) {
        return new Ownership(recaps.isMine(id, user.getName()));
    }

    @PostMapping("/{id}/events")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void event(@PathVariable String id, @RequestBody @Valid EventRequest request, Principal user) {
        recaps.addEvent(id, user.getName(), request.type());
    }
}
