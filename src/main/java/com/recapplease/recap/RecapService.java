package com.recapplease.recap;

import com.recapplease.account.DemoAccount;
import com.recapplease.account.DemoAccounts;
import com.recapplease.fan.FanProfiles;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    private final RecapStatsRepository recapStats;
    private final TwinWaveRepository waves;
    private final FanProfiles fans;
    private final RecapIds ids;
    private final FestivalProperties festival;
    private final RecapCalculator calculator;
    private final JsonMapper json;
    private final TransactionTemplate transaction;

    RecapService(SlotRepository slots, StageRepository stages, RecapRepository recaps,
            RecapConcertRepository recapConcerts, RecapPresenceRepository recapPresences,
            RecapEventRepository recapEvents, RecapImageRepository recapImages,
            RecapStatsRepository recapStats, TwinWaveRepository waves, FanProfiles fans, RecapIds ids,
            FestivalProperties festival, JsonMapper json, TransactionTemplate transaction) {
        this.slots = slots;
        this.stages = stages;
        this.recaps = recaps;
        this.recapConcerts = recapConcerts;
        this.recapPresences = recapPresences;
        this.recapEvents = recapEvents;
        this.recapImages = recapImages;
        this.recapStats = recapStats;
        this.waves = waves;
        this.fans = fans;
        this.ids = ids;
        this.festival = festival;
        this.calculator = new RecapCalculator(festival);
        this.json = json;
        this.transaction = transaction;
    }

    /** @param user the subject of the fan's token, who owns the new recap */
    Recap create(CreateRecapRequest request, String user) {
        Draft draft = draft(request, DemoAccounts.find(user).orElse(null), program(), recaps.sharedSets(),
                LocalDateTime.now(festival.zone()));
        for (int attempt = 1; ; attempt++) {
            Recap recap = draft.withId().apply(ids.next());
            try {
                save(recap, request, user, draft.presences(), false);
                return recap;
            } catch (DataIntegrityViolationException e) {
                boolean idTaken = recaps.existsById(recap.id());
                if (!idTaken || attempt == MAX_ID_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    /** The fan placed another photo: computes their recap again from all of them, under the same id. Only for the owner. */
    Recap update(String id, CreateRecapRequest request, String user) {
        return transaction.execute(status -> {
            SavedRecap saved = owned(id, user);
            List<Integer> crowd = new ArrayList<>(recaps.sharedSets());
            if (saved.isShareStats()) {
                crowd.remove((Integer) saved.getSets());   // not compared with their own
            }
            Draft draft = draft(request, DemoAccounts.find(user).orElse(null), program(), crowd, saved.getCreatedAt());
            Recap recap = draft.withId().apply(id);
            saved.update(recap, request.shareStats(), json.writeValueAsString(recap));
            recapConcerts.deleteOf(id);
            recapPresences.deleteOf(id);
            if (request.shareStats()) {
                saveStatistics(recap, draft.presences());
            } else {
                recapStats.deleteById(id);
            }
            return recap;
        });
    }

    /** Keeps the stats of a fan who shares them, and says where they stand. Nothing is kept or said for the others. */
    RecapStats.Values rank(String id, String user, RecapStats.Values stats) {
        return transaction.execute(status -> {
            if (!owned(id, user).isShareStats()) {
                return RecapStats.Values.NONE;
            }
            recapStats.save(new RecapStats(id, stats));
            // The latest recap of each fan: making ten must not count as ten fans
            Map<String, RecapStats.Values> others = new HashMap<>();
            recapStats.ofOthers(user).forEach(other -> others.put(other.fan(), other.stats().values()));
            return Percentiles.of(stats, others.values());
        });
    }

    /** Compares only fans who share their stats, and only for a fan who does too. */
    Twins.Search twin(String id, String user) {
        if (!sharesStats(id, user)) {
            return Twins.Search.PRIVATE;
        }
        Map<String, Set<Long>> others = setsOfOthers(user);
        Twins.Match match = Twins.find(recapConcerts.slotsOf(id), others);
        Twins.Nearest nearest = null;
        if (match != null) {
            Optional<TwinWave> mine = waves.findByFromFanAndToFan(user, match.account());
            Optional<TwinWave> theirs = waves.findByFromFanAndToFan(match.account(), user);
            boolean connected = Stream.of(mine, theirs).flatMap(Optional::stream).anyMatch(w -> w.getStatus() == TwinWave.Status.ACCEPTED);
            nearest = Twins.Nearest.of(match, mine.isPresent(), theirs.isPresent(), connected,
                    connected ? fans.contact(match.account()) : null);
        }
        return new Twins.Search(others.size(), nearest, waves.countByToFan(user));
    }

    /**
     * Says hi to the nearest fan, once: they are asked whether to say hi back. anonId: the one this fan saw, because by
     * now somebody else may be nearer. If they had already said hi to this fan, this is the yes: both are connected.
     */
    void wave(String id, String user, String anonId) {
        Twins.Match match = sharesStats(id, user) ? Twins.find(recapConcerts.slotsOf(id), setsOfOthers(user)) : null;
        if (match == null || !Twins.anonId(match.account()).equals(anonId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your twin has changed: open your recap again");
        }
        if (waves.existsByFromFanAndToFan(user, match.account())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(festival.zone());
        TwinWave wave = new TwinWave(user, match.account(), now, match.sharedSets());
        transaction.executeWithoutResult(status -> waves.findByFromFanAndToFan(match.account(), user).ifPresent(theirs -> {
            if (theirs.getStatus() != TwinWave.Status.DECLINED) {
                theirs.answer(true, now);
                waves.save(theirs);
                wave.answer(true, now);
            }
        }));
        try {
            waves.saveAndFlush(wave);
        } catch (DataIntegrityViolationException e) {
            // Two taps at once: the wave is there
        }
    }

    /** Whether this fan has made a recap. */
    public boolean hasRecap(String user) {
        return recaps.existsByAccountId(user);
    }

    private boolean sharesStats(String id, String user) {
        return recaps.findById(id).filter(r -> r.isOwnedBy(user)).orElseThrow(RecapService::notFound).isShareStats();
    }

    /** Account → the sets they saw, for every other real fan who shares stats. */
    private Map<String, Set<Long>> setsOfOthers(String user) {
        // The latest recap of each fan, like in rank()
        Map<String, String> latest = new HashMap<>();
        Map<String, Set<Long>> others = new HashMap<>();
        recapConcerts.ofOthers(user).forEach(row -> {
            if (!row.recapId().equals(latest.put(row.fan(), row.recapId()))) {
                others.put(row.fan(), new HashSet<>());
            }
            others.get(row.fan()).add(row.slotId());
        });
        return others;
    }

    /** Locked: two changes at once wait for each other. */
    private SavedRecap owned(String id, String user) {
        return recaps.findLockedById(id).filter(saved -> saved.isOwnedBy(user)).orElseThrow(RecapService::notFound);
    }

    /** The same recap a real fan would get, except that the simulator decides its id, time and crowd. */
    Recap createSimulated(String id, LocalDateTime createdAt, CreateRecapRequest request, Program program,
            List<Integer> crowdSets) {
        Draft draft = draft(request, null, program, crowdSets, createdAt);
        Recap recap = draft.withId().apply(id);
        save(recap, request, null, draft.presences(), true);
        return recap;
    }

    Program program() {
        return new Program(slots.findAll(), stages.findAll().stream()
                .filter(s -> s.getType() == StageType.SPONSOR_ZONE).toList());
    }

    /** @param account null for guests */
    private Draft draft(CreateRecapRequest request, DemoAccount account, Program program, List<Integer> crowdSets,
            LocalDateTime now) {
        Integer night = request.night();
        if (night != null && (night < 1 || night > festival.nights())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "night must be 1 to " + festival.nights());
        }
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

    String payload(String id, String user) {
        return readable(id, user).getPayload();
    }

    /** Every recap this fan has made, oldest first: their profile, on any device. */
    List<RecapSnapshot> history(String user) {
        return recaps.findByAccountIdOrderByCreatedAtAscIdAsc(user).stream()
                .map(saved -> RecapSnapshot.of(json.readValue(saved.getPayload(), Recap.class),
                        saved.getCard() == null ? null : json.readValue(saved.getCard(), FestivalCard.class)))
                .toList();
    }

    /** The festival ID the fan sees in their recap, for their profile. Replaces the previous one. Only for the owner. */
    void saveCard(String id, String user, FestivalCard card) {
        transaction.executeWithoutResult(status -> owned(id, user).setCard(json.writeValueAsString(card)));
    }

    boolean isMine(String id, String user) {
        return readable(id, user).isOwnedBy(user);
    }

    /** What a share preview says about a recap; empty when there is no such recap or it was not shared. */
    public Optional<RecapSummary> sharedSummary(String id) {
        return recaps.findById(id).filter(saved -> isShared(id))
                .map(saved -> RecapSummary.of(json.readValue(saved.getPayload(), Recap.class)));
    }

    /** Replaces the previous image, if any: the fan may change the poster and share again. Only for the owner. */
    public void saveImage(String id, String user, byte[] png) {
        transaction.executeWithoutResult(status -> {
            // The lock makes two uploads at once wait for each other instead of inserting twice
            owned(id, user);
            recapImages.save(new RecapImage(id, png));
        });
    }

    /** Empty when the shared recap has no image yet; 404 when there is no such recap or it was not shared. */
    public Optional<byte[]> sharedImage(String id) {
        Optional<byte[]> png = recapImages.findById(id).map(RecapImage::getPng);
        if (png.isEmpty() && !(recaps.existsById(id) && isShared(id))) {
            throw notFound();
        }
        return png;
    }

    void addEvent(String id, String user, RecapEventType type) {
        readable(id, user);
        saveEvent(id, type);
    }

    /** Someone opened the public link of a shared recap. */
    public void countVisit(String id) {
        saveEvent(id, RecapEventType.LINK_VISIT);
    }

    private void saveEvent(String id, RecapEventType type) {
        recapEvents.save(new RecapEvent(id, type, LocalDateTime.now(festival.zone())));
    }

    /** The owner's recap, or one its owner shared. Anything else looks like it does not exist. */
    private SavedRecap readable(String id, String user) {
        return recaps.findById(id).filter(saved -> saved.isOwnedBy(user) || isShared(id))
                .orElseThrow(RecapService::notFound);
    }

    /** Shared by its owner: only they can upload the poster or be the first to send SHARE. */
    private boolean isShared(String id) {
        return recapImages.existsById(id) || recapEvents.existsByRecapIdAndType(id, RecapEventType.SHARE);
    }

    /** All rows or none. */
    private void save(Recap recap, CreateRecapRequest request, String user, List<Presence> presences,
            boolean simulated) {
        String payload = json.writeValueAsString(recap);
        transaction.executeWithoutResult(status -> {
            recaps.saveAndFlush(new SavedRecap(recap, request.shareStats(), user, payload, simulated));
            if (request.shareStats()) {
                saveStatistics(recap, presences);
            }
        });
    }

    private void saveStatistics(Recap recap, List<Presence> presences) {
        recapConcerts.saveAll(recap.concerts().stream().map(c -> new RecapConcert(recap.id(), c)).toList());
        recapPresences.saveAll(presences.stream()
                .map(p -> new RecapPresence(recap.id(), p.stageId(), p.at())).toList());
    }

    private boolean isFromNight(LocalDateTime at, int night) {
        return at != null && festival.nightOf(at) == night;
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
