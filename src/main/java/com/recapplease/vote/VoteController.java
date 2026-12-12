package com.recapplease.vote;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** "Who should play next year?", the last track of the recap. */
@RestController
class VoteController {

    private final VoteService votes;

    VoteController(VoteService votes) {
        this.votes = votes;
    }

    record VoteRequest(@NotBlank @Size(max = Vote.MAX_NAME) String artist) {
    }

    /** artist is null when the fan has not voted. */
    record MyVote(String artist) {
    }

    @PostMapping("/api/votes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void vote(@RequestBody @Valid VoteRequest request, Principal user) {
        votes.vote(user.getName(), request.artist());
    }

    @GetMapping("/api/votes/mine")
    MyVote mine(Principal user) {
        return new MyVote(votes.voteOf(user.getName()));
    }

    @GetMapping("/api/admin/stats/votes")
    List<ArtistVotes> results() {
        return votes.results();
    }
}
