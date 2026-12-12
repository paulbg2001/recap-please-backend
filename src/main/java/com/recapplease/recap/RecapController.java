package com.recapplease.recap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
