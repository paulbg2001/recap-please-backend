package com.recapplease.recap;

import com.recapplease.checkin.CheckinSimulator;
import com.recapplease.lineup.FestivalProperties;
import com.recapplease.raffle.RaffleSimulator;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Fills the database with simulated recaps, made exactly like real ones, for the demo dashboard. */
@Service
public class RecapSimulator {

    /** Everything runs in one request and one transaction: keep it short. */
    static final int MAX_FANS = 1000;

    private final RecapService service;
    private final RecapRepository recaps;
    private final RecapConcertRepository recapConcerts;
    private final RecapPresenceRepository recapPresences;
    private final RecapEventRepository recapEvents;
    private final RecapImageRepository recapImages;
    private final FestivalProperties festival;
    private final EntityManager entityManager;
    private final CheckinSimulator checkins;
    private final RaffleSimulator raffle;

    RecapSimulator(RecapService service, RecapRepository recaps, RecapConcertRepository recapConcerts,
            RecapPresenceRepository recapPresences, RecapEventRepository recapEvents,
            RecapImageRepository recapImages, FestivalProperties festival, EntityManager entityManager,
            CheckinSimulator checkins, RaffleSimulator raffle) {
        this.service = service;
        this.recaps = recaps;
        this.recapConcerts = recapConcerts;
        this.recapPresences = recapPresences;
        this.recapEvents = recapEvents;
        this.recapImages = recapImages;
        this.festival = festival;
        this.entityManager = entityManager;
        this.checkins = checkins;
        this.raffle = raffle;
    }

    /** All fans or none. The same seed and program give the same recaps and events. */
    @Transactional
    public int simulate(int fans, long seed) {
        if (fans < 1 || fans > MAX_FANS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fans must be 1 to " + MAX_FANS);
        }
        if (recaps.existsByIdAndSimulatedTrue(SimulatedFans.id(seed, 0, 0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seed " + seed + " is already simulated: delete the simulation or use another seed");
        }
        RecapService.Program program = service.program();
        SimulatedFans generator = new SimulatedFans(program.slots(), program.sponsorZones(), festival);
        if (!generator.hasSets()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The program has no sets to simulate");
        }

        Set<String> takenIds = new HashSet<>(recaps.allIds());
        // Simulated fans are compared with each other only, so that real recaps don't change the result
        List<Integer> crowdSets = new ArrayList<>();
        for (int index = 0; index < fans; index++) {
            SimulatedFans.Fan fan = generator.fan(seed, index);
            String id = freeId(seed, index, takenIds);
            Recap recap = service.createSimulated(id, fan.createdAt(), fan.request(), program, crowdSets);
            crowdSets.add(recap.concerts().size());
            recapEvents.saveAll(fan.events().stream().map(e -> new RecapEvent(id, e.type(), e.at())).toList());
            // Otherwise every flush re-checks the rows of all previous fans
            entityManager.flush();
            entityManager.clear();
        }
        checkins.simulate(fans, seed);
        raffle.simulate();
        return fans;
    }

    /** Every table that refers to a recap must be cleaned here. Real recaps are never touched. */
    @Transactional
    public int deleteSimulated() {
        recapConcerts.deleteSimulated();
        recapPresences.deleteSimulated();
        recapEvents.deleteSimulated();
        recapImages.deleteSimulated();
        raffle.deleteSimulated();
        checkins.deleteSimulated();
        return recaps.deleteSimulated();
    }

    private static String freeId(long seed, int index, Set<String> takenIds) {
        for (int attempt = 0; ; attempt++) {
            String id = SimulatedFans.id(seed, index, attempt);
            if (takenIds.add(id)) {
                return id;
            }
        }
    }
}
