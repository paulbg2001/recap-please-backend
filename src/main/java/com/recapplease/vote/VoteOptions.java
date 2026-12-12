package com.recapplease.vote;

import com.recapplease.lineup.SlotRepository;
import com.recapplease.stats.Anonymity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Four names to vote for: artists like the ones the fan saw, who weren't at this festival.
 * Who is like whom is our own list, related-artists.csv.
 */
@Component
class VoteOptions {

    static final int MAX_OPTIONS = 4;

    /** percent: of all votes; null until there are enough of them. */
    record Option(String name, Integer percent) {
    }

    private final SlotRepository slots;
    private final VoteRepository votes;
    /** Artist key → the names like it, best first. */
    private final Map<String, List<String>> related;

    VoteOptions(SlotRepository slots, VoteRepository votes) throws IOException {
        this.slots = slots;
        this.votes = votes;
        this.related = new ClassPathResource("data/related-artists.csv").getContentAsString(StandardCharsets.UTF_8)
                .lines().skip(1).filter(line -> !line.isBlank()).map(line -> line.split(",", 2))
                .collect(Collectors.toMap(v -> key(v[0]), v -> List.of(v[1].split(";")), (a, b) -> a, LinkedHashMap::new));
    }

    /** @param seen the fan's top artists, the favourite first */
    List<Option> of(List<String> seen) {
        Set<String> lineup = slots.findAll().stream().map(s -> key(s.getArtist())).collect(Collectors.toSet());
        Map<String, String> names = new LinkedHashMap<>();
        collect(seen.stream().map(VoteOptions::key).toList(), lineup, names);
        // Too few: people like the rest of the lineup
        collect(related.keySet().stream().filter(lineup::contains).toList(), lineup, names);

        Map<String, Long> counts = votes.findAll().stream()
                .collect(Collectors.groupingBy(Vote::getArtistKey, Collectors.counting()));
        long all = votes.count();
        return names.entrySet().stream().limit(MAX_OPTIONS)
                .map(e -> new Option(e.getValue(), percent(counts.getOrDefault(e.getKey(), 0L), all)))
                .toList();
    }

    private static Integer percent(long count, long all) {
        return Anonymity.hideIfFew(all, (int) Math.round(100.0 * count / Math.max(1, all)));
    }

    /** Everybody's first name, then everybody's second, so that one artist doesn't fill the list. */
    private void collect(List<String> artists, Set<String> lineup, Map<String, String> names) {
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
}
