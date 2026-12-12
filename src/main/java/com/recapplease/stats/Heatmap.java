package com.recapplease.stats;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.Stage;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Distinct fans at each stage in each interval: values[stage][time], null below the anonymity threshold. */
record Heatmap(List<String> stages, List<LocalDateTime> times, List<List<Integer>> values) {

    /** Long enough to gather a crowd, short enough to see it move between stages. */
    static final Duration INTERVAL = Duration.ofMinutes(30);

    /** A fan was at this stage at this time. */
    record Presence(String recapId, long stageId, LocalDateTime at) {
    }

    private record Cell(long stageId, long interval) {
    }

    /** Presences outside the program's hours, or at other places than the given stages, are not counted. */
    static Heatmap of(List<Stage> stages, List<Slot> program, List<Presence> presences) {
        List<String> names = stages.stream().map(Stage::getName).toList();
        if (program.isEmpty()) {
            return new Heatmap(names, List.of(), stages.stream().map(s -> List.<Integer>of()).toList());
        }
        LocalDateTime start = program.stream().map(Slot::getStartsAt).min(Comparator.naturalOrder()).orElseThrow();
        LocalDateTime end = program.stream().map(Slot::getEndsAt).max(Comparator.naturalOrder()).orElseThrow();
        List<LocalDateTime> times = Stream.iterate(start, t -> t.isBefore(end), t -> t.plus(INTERVAL)).toList();

        Map<Cell, Set<String>> fans = new HashMap<>();
        for (Presence p : presences) {
            if (!p.at().isBefore(start) && p.at().isBefore(end)) {
                long interval = Duration.between(start, p.at()).dividedBy(INTERVAL);
                fans.computeIfAbsent(new Cell(p.stageId(), interval), c -> new HashSet<>()).add(p.recapId());
            }
        }
        List<List<Integer>> values = stages.stream().map(stage -> IntStream.range(0, times.size())
                .mapToObj(i -> fans.getOrDefault(new Cell(stage.getId(), i), Set.of()).size())
                .map(count -> Anonymity.hideIfFew(count, count)).toList()).toList();
        return new Heatmap(names, times, values);
    }
}
