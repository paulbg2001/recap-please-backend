package com.recapplease.stats;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.SlotRepository;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import com.recapplease.lineup.StageType;
import com.recapplease.recap.PersonaKey;
import com.recapplease.recap.RecapEventType;
import com.recapplease.stats.StatsQueries.Audience;
import com.recapplease.stats.StatsQueries.EventCount;
import com.recapplease.stats.StatsQueries.PersonaCount;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class StatsService {

    private final SlotRepository slots;
    private final StageRepository stages;
    private final StatsQueries queries;
    private final int viewsPerShare;

    private final FestivalProperties festival;
    private final Clock clock;

    StatsService(SlotRepository slots, StageRepository stages, StatsQueries queries,
            @Value("${app.views-per-share}") int viewsPerShare, FestivalProperties festival, Clock clock) {
        this.slots = slots;
        this.stages = stages;
        this.queries = queries;
        this.viewsPerShare = viewsPerShare;
        this.festival = festival;
        this.clock = clock;
    }

    /** Every set of the program, the most seen first. */
    List<ConcertStat> concerts() {
        Map<Long, Audience> audiences = queries.audiences().stream()
                .collect(Collectors.toMap(Audience::slotId, Function.identity()));
        return slots.findAll(Sort.by("startsAt", "id")).stream()
                .map(slot -> concertStat(SlotView.of(slot), audiences.get(slot.getId())))
                // By the published number: hidden sets stay in program order, so their rank gives nothing away
                .sorted(Comparator.comparing(ConcertStat::fans, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    Heatmap heatmap() {
        List<Stage> musicStages = stages.findAll(Sort.by("id")).stream()
                .filter(s -> s.getType() == StageType.STAGE).toList();
        return Heatmap.of(musicStages, slots.findAll(),
                queries.presences(musicStages.stream().map(Stage::getId).toList()));
    }

    /** Every place that gives tokens or has given some, in map order. */
    List<ActivationStat> activations() {
        Map<Long, List<ActivationStat.Visit>> visits = queries.visits().stream()
                .collect(Collectors.groupingBy(ActivationStat.Visit::placeId));
        return stages.findAll(Sort.by("id")).stream()
                .filter(s -> s.getType() != StageType.STAGE)
                .filter(s -> visits.containsKey(s.getId()) || s.getTokens() != null && s.getTokens() > 0)
                .map(s -> ActivationStat.of(s.getId(), s.getName(), s.getSponsor(),
                        visits.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    ActivationTotals activationTotals() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), festival.zone());
        return ActivationTotals.of(queries.visits(), ActivationTotals.festivalDay(now));
    }

    Reach reach() {
        Map<RecapEventType, Long> events = queries.events().stream()
                .collect(Collectors.toMap(EventCount::type, EventCount::count));
        long shares = events.getOrDefault(RecapEventType.SHARE, 0L);
        return new Reach(queries.recaps(), shares,
                events.getOrDefault(RecapEventType.LINK_VISIT, 0L),
                events.getOrDefault(RecapEventType.TICKETS_CLICK, 0L),
                shares * viewsPerShare,
                events.getOrDefault(RecapEventType.PRESALE_SHOWN, 0L),
                0, // Presale codes come with N1
                events.getOrDefault(RecapEventType.AFTERMOVIE_OPT_IN, 0L));
    }

    PersonaStats personas() {
        Map<PersonaKey, Long> counts = queries.personas().stream()
                .collect(Collectors.toMap(PersonaCount::persona, PersonaCount::recaps));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return new PersonaStats(Anonymity.hideIfFew(total, Arrays.stream(PersonaKey.values())
                .map(key -> personaShare(key, counts.getOrDefault(key, 0L), total)).toList()));
    }

    private static PersonaStats.Share personaShare(PersonaKey key, long recaps, long total) {
        // total can be 0 here: the list is built before it is hidden
        int percent = total == 0 ? 0 : (int) Math.round(100.0 * recaps / total);
        return new PersonaStats.Share(key, Anonymity.hideIfFew(recaps, percent));
    }

    /** Ratings come with N1. */
    private static ConcertStat concertStat(SlotView slot, Audience audience) {
        if (audience == null) {
            return new ConcertStat(slot, null, null, null, 0);
        }
        long fans = audience.fans();
        return new ConcertStat(slot, Anonymity.hideIfFew(fans, Math.toIntExact(fans)),
                Anonymity.hideIfFew(fans, (int) Math.round(audience.avgMinutes())), null, 0);
    }
}
