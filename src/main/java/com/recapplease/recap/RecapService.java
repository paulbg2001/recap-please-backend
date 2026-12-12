package com.recapplease.recap;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotRepository;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import com.recapplease.lineup.StageType;
import com.recapplease.matching.Concert;
import com.recapplease.matching.MatchStatus;
import com.recapplease.matching.PhotoMatch;
import com.recapplease.matching.PhotoMatcher;
import com.recapplease.matching.PhotoPoint;
import com.recapplease.recap.RecapCalculator.PlacedPhoto;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
class RecapService {

    private static final int MAX_ID_ATTEMPTS = 5;

    /** What statistics keep of a photo: where, as a stage or zone, and when. */
    private record Presence(long stageId, LocalDateTime at) {
    }

    private final SlotRepository slots;
    private final StageRepository stages;
    private final RecapRepository recaps;
    private final RecapConcertRepository recapConcerts;
    private final RecapPresenceRepository recapPresences;
    private final RecapEventRepository recapEvents;
    private final RecapIds ids;
    private final FestivalProperties festival;
    private final RecapCalculator calculator;
    private final JsonMapper json;
    private final TransactionTemplate transaction;

    RecapService(SlotRepository slots, StageRepository stages, RecapRepository recaps,
            RecapConcertRepository recapConcerts, RecapPresenceRepository recapPresences,
            RecapEventRepository recapEvents, RecapIds ids, FestivalProperties festival, JsonMapper json,
            TransactionTemplate transaction) {
        this.slots = slots;
        this.stages = stages;
        this.recaps = recaps;
        this.recapConcerts = recapConcerts;
        this.recapPresences = recapPresences;
        this.recapEvents = recapEvents;
        this.ids = ids;
        this.festival = festival;
        this.calculator = new RecapCalculator(festival);
        this.json = json;
        this.transaction = transaction;
    }

    Recap create(CreateRecapRequest request) {
        Integer night = request.night();
        if (night != null && (night < 1 || night > festival.nights())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "night must be 1 to " + festival.nights());
        }
        List<Slot> program = slots.findAll();
        PhotoMatcher matcher = new PhotoMatcher(program, festival.zone());
        List<PhotoPoint> photos = request.photos().stream()
                .filter(p -> night == null || isFromNight(matcher.festivalTime(p), night))
                .toList();
        List<PhotoMatch> matches = matcher.match(photos).photos();
        requireValidChoices(matches, request.choices());
        List<Concert> concerts = matcher.concertsFrom(photos, matches, request.choices());
        if (concerts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_CONCERTS");
        }

        Map<Long, Long> stageIdBySlot = program.stream()
                .collect(Collectors.toMap(Slot::getId, s -> s.getStage().getId()));
        List<Stage> sponsorZones = stages.findAll().stream()
                .filter(s -> s.getType() == StageType.SPONSOR_ZONE).toList();
        List<PlacedPhoto> placed = new ArrayList<>();
        List<Presence> presences = new ArrayList<>();
        for (int i = 0; i < photos.size(); i++) {
            PhotoPoint photo = photos.get(i);
            LocalDateTime at = matcher.festivalTime(photo);
            SlotView slot = PhotoMatcher.slotOf(matches.get(i), request.choices());
            // An old photo picked by mistake must not become "last one out"
            if (at == null || slot == null && !festival.isDuring(at)) {
                continue;
            }
            placed.add(new PlacedPhoto(at, slot));
            if (slot != null) {
                presences.add(new Presence(stageIdBySlot.get(slot.id()), at));
            }
            sponsorZones.stream().filter(photo::isWithin)
                    .forEach(zone -> presences.add(new Presence(zone.getId(), at)));
        }

        LocalDateTime createdAt = LocalDateTime.now(festival.zone()).truncatedTo(ChronoUnit.SECONDS);
        Map<String, Integer> minutesByStage = RecapCalculator.minutesByStage(concerts);
        Recap.Crowd crowd = RecapCalculator.crowd(concerts.size(), recaps.sharedSets());
        for (int attempt = 1; ; attempt++) {
            String id = ids.next();
            Recap recap = new Recap(id, createdAt,
                    new Recap.Festival(festival.name(), festival.year(), festival.nights()),
                    night, photos.size(), concerts,
                    concerts.stream().mapToInt(Concert::minutes).sum(),
                    minutesByStage.keySet().iterator().next(), minutesByStage,
                    calculator.latestPhoto(placed), RecapCalculator.peak(placed),
                    calculator.persona(concerts, placed), calculator.quiz(id, concerts, program), crowd, null);
            try {
                save(recap, request, presences);
                return recap;
            } catch (DataIntegrityViolationException e) {
                boolean idTaken = recaps.existsById(id);
                if (!idTaken || attempt == MAX_ID_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    String payload(String id) {
        return recaps.findById(id).map(SavedRecap::getPayload).orElseThrow(RecapService::notFound);
    }

    void addEvent(String id, RecapEventType type) {
        if (!recaps.existsById(id)) {
            throw notFound();
        }
        recapEvents.save(new RecapEvent(id, type, LocalDateTime.now(festival.zone())));
    }

    /** All rows or none. */
    private void save(Recap recap, CreateRecapRequest request, List<Presence> presences) {
        String payload = json.writeValueAsString(recap);
        transaction.executeWithoutResult(status -> {
            recaps.saveAndFlush(new SavedRecap(recap, request.shareStats(), request.accountId(), payload));
            if (request.shareStats()) {
                recapConcerts.saveAll(recap.concerts().stream().map(c -> new RecapConcert(recap.id(), c)).toList());
                recapPresences.saveAll(presences.stream()
                        .map(p -> new RecapPresence(recap.id(), p.stageId(), p.at())).toList());
            }
        });
    }

    private boolean isFromNight(LocalDateTime at, int night) {
        return at != null && festival.nightOf(at) == night;
    }

    private static void requireValidChoices(List<PhotoMatch> matches, Map<String, Long> choices) {
        boolean invalid = matches.stream().anyMatch(m -> m.status() == MatchStatus.AMBIGUOUS
                && choices.get(m.photoId()) != null && PhotoMatcher.slotOf(m, choices) == null);
        if (invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A choice is not one of the sets playing when its photo was taken");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Recap not found");
    }
}
