package com.recapplease.vote;

import com.recapplease.lineup.SlotRepository;
import com.recapplease.stats.Anonymity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Four names to vote for: artists like the ones the fan saw, who weren't at this festival.
 * Who is like whom is the organizer's list from /admin, or our own, related-artists.csv, until there is one.
 */
@Component
class VoteOptions {

    static final int MAX_OPTIONS = 4;
    static final int MAX_CANDIDATES = 100;

    /** percent: of all votes; null until there are enough of them. */
    record Option(String name, Integer percent) {
    }

    /** As /admin edits it. relatedTo: lineup artists. */
    record Candidate(String name, List<String> relatedTo) {
    }

    /** defaults: our own list, until the organizer saves theirs. */
    record Candidates(List<Candidate> candidates, boolean defaults) {
    }

    private final SlotRepository slots;
    private final VoteRepository votes;
    private final VoteCandidateRepository saved;
    /** Artist key → the names like it, best first, from related-artists.csv. */
    private final Map<String, List<String>> defaults;

    VoteOptions(SlotRepository slots, VoteRepository votes, VoteCandidateRepository saved) throws IOException {
        this.slots = slots;
        this.votes = votes;
        this.saved = saved;
        this.defaults = new ClassPathResource("data/related-artists.csv").getContentAsString(StandardCharsets.UTF_8)
                .lines().skip(1).filter(line -> !line.isBlank()).map(line -> line.split(",", 2))
                .collect(Collectors.toMap(v -> key(v[0]), v -> List.of(v[1].split(";")), (a, b) -> a, LinkedHashMap::new));
    }

    /** @param seen the fan's top artists, the favourite first */
    @Transactional(readOnly = true)
    List<Option> of(List<String> seen) {
        Set<String> lineup = slots.findAll().stream().map(s -> key(s.getArtist())).collect(Collectors.toSet());
        List<VoteCandidate> list = saved.findAllByOrderBySortAscIdAsc();
        Map<String, List<String>> related = list.isEmpty() ? defaults : related(list);

        Map<String, String> names = new LinkedHashMap<>();
        collect(related, seen.stream().map(VoteOptions::key).toList(), lineup, names);
        // Too few: people like the rest of the lineup, then whoever the organizer put to the vote
        collect(related, related.keySet().stream().filter(lineup::contains).toList(), lineup, names);
        list.stream().filter(c -> !lineup.contains(key(c.getName()))).forEach(c -> names.putIfAbsent(key(c.getName()), c.getName()));

        Map<String, Long> counts = votes.findAll().stream()
                .collect(Collectors.groupingBy(Vote::getArtistKey, Collectors.counting()));
        long all = votes.count();
        return names.entrySet().stream().limit(MAX_OPTIONS)
                .map(e -> new Option(e.getValue(), percent(counts.getOrDefault(e.getKey(), 0L), all)))
                .toList();
    }

    @Transactional(readOnly = true)
    Candidates candidates() {
        List<VoteCandidate> list = saved.findAllByOrderBySortAscIdAsc();
        if (!list.isEmpty()) {
            return new Candidates(list.stream().map(c -> new Candidate(c.getName(), c.getRelatedTo())).toList(), false);
        }
        // Our list turned around: each name, with the lineup artists it is like, in the order the file gives them
        Map<String, Candidate> byName = new LinkedHashMap<>();
        Map<String, String> lineupNames = slots.findAll().stream()
                .collect(Collectors.toMap(s -> key(s.getArtist()), s -> s.getArtist(), (a, b) -> a));
        int longest = defaults.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (Map.Entry<String, List<String>> e : defaults.entrySet()) {
                if (i >= e.getValue().size()) {
                    continue;
                }
                String name = e.getValue().get(i);
                Candidate before = byName.getOrDefault(key(name), new Candidate(name, List.of()));
                List<String> related = new ArrayList<>(before.relatedTo());
                related.add(lineupNames.getOrDefault(e.getKey(), e.getKey()));
                byName.put(key(name), new Candidate(before.name(), related));
            }
        }
        return new Candidates(List.copyOf(byName.values()), true);
    }

    /** Replaces the whole list. An empty one goes back to our own. */
    @Transactional
    Candidates replace(List<Candidate> candidates) {
        if (candidates.size() > MAX_CANDIDATES) {
            throw bad("At most " + MAX_CANDIDATES + " artists");
        }
        Set<String> keys = new HashSet<>();
        List<VoteCandidate> rows = IntStream.range(0, candidates.size()).mapToObj(i -> {
            Candidate c = candidates.get(i);
            String name = c.name() == null ? "" : ArtistName.of(c.name()).text();
            if (name.isEmpty() || name.length() > Vote.MAX_NAME) {
                throw bad("Each artist needs a name of at most " + Vote.MAX_NAME + " letters");
            }
            if (!keys.add(key(name))) {
                throw bad(name + " is on the list twice");
            }
            List<String> related = c.relatedTo() == null ? List.of()
                    : c.relatedTo().stream().filter(r -> r != null && !r.isBlank()).map(String::strip).distinct().toList();
            if (related.stream().anyMatch(r -> r.contains(";"))) {
                throw bad("An artist's name can't contain ';'");
            }
            return new VoteCandidate(name, related, i);
        }).toList();
        saved.deleteAllInBatch();
        saved.saveAll(rows);
        return candidates();
    }

    /** Lineup artist key → the candidates like it, in the organizer's order. */
    private static Map<String, List<String>> related(List<VoteCandidate> list) {
        Map<String, List<String>> related = new LinkedHashMap<>();
        for (VoteCandidate c : list) {
            for (String artist : c.getRelatedTo()) {
                related.computeIfAbsent(key(artist), k -> new ArrayList<>()).add(c.getName());
            }
        }
        return related;
    }

    private static Integer percent(long count, long all) {
        return Anonymity.hideIfFew(all, (int) Math.round(100.0 * count / Math.max(1, all)));
    }

    /** Everybody's first name, then everybody's second, so that one artist doesn't fill the list. */
    private static void collect(Map<String, List<String>> related, List<String> artists, Set<String> lineup, Map<String, String> names) {
        List<List<String>> lists = artists.stream().map(a -> related.getOrDefault(a, List.of())).toList();
        int longest = lists.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (List<String> list : lists) {
                if (i < list.size() && !lineup.contains(key(list.get(i)))) {
                    names.putIfAbsent(key(list.get(i)), list.get(i));
                }
            }
        }
    }

    private static String key(String name) {
        return ArtistName.of(name).key();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
