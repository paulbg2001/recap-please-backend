package com.recapplease.vote;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.List;

/** An artist the organizer puts to the vote, and the lineup artists whose fans see it first. */
@Entity
@Table(name = "vote_candidate")
class VoteCandidate {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, length = Vote.MAX_NAME)
    private String name;

    /** Lineup artists, "Yeat;Playboi Carti". Empty: shown to anyone, once the related ones are in. */
    @Column(nullable = false, length = 1000)
    private String relatedTo;

    /** The organizer's order: the first ones are offered first. */
    private int sort;

    protected VoteCandidate() {
    }

    VoteCandidate(String name, List<String> relatedTo, int sort) {
        this.name = name;
        this.relatedTo = String.join(";", relatedTo);
        this.sort = sort;
    }

    String getName() { return name; }
    List<String> getRelatedTo() { return relatedTo.isEmpty() ? List.of() : Arrays.asList(relatedTo.split(";")); }
    int getSort() { return sort; }
}
