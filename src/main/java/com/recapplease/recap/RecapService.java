package com.recapplease.recap;

import com.recapplease.account.DemoAccount;
import com.recapplease.account.DemoAccounts;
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
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class RecapService {

    private static final int MAX_ID_ATTEMPTS = 5;

    /** What statistics keep of a photo: where, as a stage or zone, and when. */
    private record Presence(long stageId, LocalDateTime at) {
    }

    /** The festival program a recap is computed against. Loaded once and shared by all simulated fans. */
    record Program(List<Slot> slots, List<Stage> sponsorZones) {
    }

    /** A computed recap, waiting for its id (the quiz order depends on it). */
    private record Draft(Function<String, Recap> withId, List<Presence> presences) {
    }

    private final SlotRepository slots;
    private final StageRepository stages;
    private final RecapRepository recaps;
    private final RecapConcertRepository recapConcerts;
    private final RecapPresenceRepository recapPresences;
    private final RecapEventRepository recapEvents;
    private final RecapImageRepository recapImages;
    private final RecapIds ids;
    private final FestivalProperties festival;
    private final RecapCalculator calculator;
    private final JsonMapper json;
    private final TransactionTemplate transaction;

    RecapService(SlotRepository slots, StageRepository stages, RecapRepository recaps,
            RecapConcertRepository recapConcerts, RecapPresenceRepository recapPresences,
            RecapEventRepository recapEvents, RecapImageRepository recapImages, RecapIds ids,
            FestivalProperties festival, JsonMapper json, TransactionTemplate transaction) {
        this.slots = slots;
        this.stages = stages;
        this.recaps = recaps;
        this.recapConcerts = recapConcerts;
        this.recapPresences = recapPresences;
        this.recapEvents = recapEvents;
        this.recapImages = recapImages;
        this.ids = ids;
        this.festival = festival;
        this.calculator = new RecapCalculator(festival);
        this.json = json;
        this.transaction = transaction;
    }

    Recap create(CreateRecapRequest request) {
        Draft draft = draft(request, program(), recaps.sharedSets(), LocalDateTime.now(festival.zone()));
        for (int attempt = 1; ; attempt++) {
            Recap recap = draft.withId().apply(ids.next());
            try {
                save(recap, request, draft.presences(), false);
                return recap;
            } catch (DataIntegrityViolationException e) {
                boolean idTaken = recaps.existsById(recap.id());
                if (!idTaken || attempt == MAX_ID_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    /** The same recap a real fan would get, except that the simulator decides its id, time and crowd. */
    Recap createSimulated(String id, LocalDateTime createdAt, CreateRecapRequest request, Program program,
            List<Integer> crowdSets) {
        Draft draft = draft(request, program, crowdSets, createdAt);
        Recap recap = draft.withId().apply(id);
        save(recap, request, draft.presences(), true);
        return recap;
    }

    Program program() {
        return new Program(slots.findAll(), stages.findAll().stream()
                .filter(s -> s.getType() == StageType.SPONSOR_ZONE).toList());
    }

    private Draft draft(CreateRecapRequest request, Program program, List<Integer> crowdSets, LocalDateTime now) {
        Integer night = request.night();
        if (night != null && (night < 1 || night > festival.nights())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "night must be 1 to " + festival.nights());
        }
        DemoAccount account = accountOf(request);
        PhotoMatcher matcher = new PhotoMatcher(program.slots(), festival.zone());
        List<PhotoPoint> photos = request.photos().stream()
                .filter(p -> night == null || isFromNight(matcher.festivalTime(p), night))
                .filter(p -> account == null || isPresenceVerified(p, matcher.festivalTime(p), account))
                .toList();
        List<PhotoMatch> matches = matcher.match(photos).photos();
        requireValidChoices(matches, request.choices());
        List<Concert> concerts = matcher.concertsFrom(photos, matches, request.choices());
        if (concerts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_CONCERTS");
        }

        Map<Long, Long> stageIdBySlot = program.slots().stream()
                .collect(Collectors.toMap(Slot::getId, s -> s.getStage().getId()));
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
            program.sponsorZones().stream().filter(photo::isWithin)
                    .forEach(zone -> presences.add(new Presence(zone.getId(), at)));
        }

        LocalDateTime createdAt = now.truncatedTo(ChronoUnit.SECONDS);
        Map<String, Integer> minutesByStage = RecapCalculator.minutesByStage(concerts);
        Recap.Crowd crowd = RecapCalculator.crowd(concerts.size(), crowdSets);
        Function<String, Recap> withId = id -> new Recap(id, createdAt,
                new Recap.Festival(festival.name(), festival.year(), festival.nights()),
                night, photos.size(), concerts,
                concerts.stream().mapToInt(Concert::minutes).sum(),
                minutesByStage.keySet().iterator().next(), minutesByStage,
                calculator.latestPhoto(placed), RecapCalculator.peak(placed),
                calculator.persona(concerts, placed), calculator.quiz(id, concerts, program.slots()), crowd, null);
        return new Draft(withId, presences);
    }

    String payload(String id) {
        return recaps.findById(id).map(SavedRecap::getPayload).orElseThrow(RecapService::notFound);
    }

    /** What a share preview says about a recap; empty when there is no such recap. */
    public Optional<RecapSummary> summary(String id) {
        return recaps.findById(id).map(saved -> RecapSummary.of(json.readValue(saved.getPayload(), Recap.class)));
    }

    /** Replaces the previous image, if any: the fan may change the poster and share again. */
    public void saveImage(String id, byte[] png) {
        transaction.executeWithoutResult(status -> {
            // The lock makes two uploads at once wait for each other instead of inserting twice
            recaps.findLockedById(id).orElseThrow(RecapService::notFound);
            recapImages.save(new RecapImage(id, png));
        });
    }

    /** Empty when the recap has no image yet; 404 when there is no such recap. */
    public Optional<byte[]> image(String id) {
        Optional<byte[]> png = recapImages.findById(id).map(RecapImage::getPng);
        if (png.isEmpty() && !recaps.existsById(id)) {
            throw notFound();
        }
        return png;
    }

    public void addEvent(String id, RecapEventType type) {
        if (!recaps.existsById(id)) {
            throw notFound();
        }
        recapEvents.save(new RecapEvent(id, type, LocalDateTime.now(festival.zone())));
    }

    /** All rows or none. */
    private void save(Recap recap, CreateRecapRequest request, List<Presence> presences, boolean simulated) {
        String payload = json.writeValueAsString(recap);
        transaction.executeWithoutResult(status -> {
            recaps.saveAndFlush(new SavedRecap(recap, request.shareStats(), request.accountId(), payload,
                    simulated));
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

    /** Null for guests. */
    private static DemoAccount accountOf(CreateRecapRequest request) {
        if (request.accountId() == null) {
            return null;
        }
        return DemoAccounts.find(request.accountId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown demo account"));
    }

    /** Without GPS, only the ticket scan can tell that the fan was there that night. No time: no night to check. */
    private boolean isPresenceVerified(PhotoPoint photo, LocalDateTime at, DemoAccount account) {
        return photo.hasGps() || at == null || account.wasScannedOn(festival.nightOf(at));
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
