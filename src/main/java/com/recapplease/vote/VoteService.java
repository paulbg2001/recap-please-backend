package com.recapplease.vote;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.stats.Anonymity;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class VoteService {

    private final VoteRepository votes;
    private final FestivalProperties festival;
    private final Clock clock;

    VoteService(VoteRepository votes, FestivalProperties festival, Clock clock) {
        this.votes = votes;
        this.festival = festival;
        this.clock = clock;
    }

    /** @param fan the subject of the token */
    void vote(String fan, String artist) {
        try {
            votes.saveAndFlush(new Vote(fan, ArtistName.of(artist), LocalDateTime.ofInstant(clock.instant(), festival.zone())));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already voted");
        }
    }

    /** Null when the fan has not voted. */
    String voteOf(String fan) {
        return votes.findByFan(fan).map(Vote::getArtist).orElse(null);
    }

    /** Every name, the most wanted first. Fans never see this list: the names are whatever they typed. */
    List<ArtistVotes> results() {
        return votes.findAll(Sort.by("id")).stream().collect(Collectors.groupingBy(Vote::getArtistKey)).values().stream()
                .map(same -> new ArtistVotes(same.getFirst().getArtist(), Anonymity.hideIfFew(same.size(), same.size())))
                // By the published number: the order of the hidden ones gives nothing away
                .sorted(Comparator.comparing(ArtistVotes::votes, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ArtistVotes::artist, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
