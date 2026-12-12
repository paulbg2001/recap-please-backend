package com.recapplease.vote;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** "Who should play next year?", the last track of the recap. */
@RestController
class VoteController {

    private static final int MAX_SEEN = 10;

    private final VoteService votes;
    private final VoteOptions options;

    VoteController(VoteService votes, VoteOptions options) {
        this.votes = votes;
        this.options = options;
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

    /** artist: the fan's top artists, the favourite first. */
    @GetMapping("/api/votes/options")
    List<VoteOptions.Option> options(@RequestParam(defaultValue = "") List<String> artist) {
        return options.of(artist.stream().limit(MAX_SEEN).toList());
    }

    @GetMapping("/api/votes/mine")
    MyVote mine(Principal user) {
        return new MyVote(votes.voteOf(user.getName()));
    }

    @GetMapping("/api/admin/stats/votes")
    List<ArtistVotes> results() {
        return votes.results();
    }

    record CandidatesRequest(@NotNull List<VoteOptions.Candidate> candidates) {
    }

    /** Who fans are offered to vote for (/admin, Fans). */
    @GetMapping("/api/admin/vote/candidates")
    VoteOptions.Candidates candidates() {
        return options.candidates();
    }

    @PutMapping("/api/admin/vote/candidates")
    VoteOptions.Candidates saveCandidates(@RequestBody @Valid CandidatesRequest request) {
        return options.replace(request.candidates());
    }
}
