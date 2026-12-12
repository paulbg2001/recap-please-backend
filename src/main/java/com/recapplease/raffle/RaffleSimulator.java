package com.recapplease.raffle;

import com.recapplease.checkin.CheckinSimulator;
import com.recapplease.lineup.FestivalProperties;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Half of the simulated fans with tokens enter the raffle, so that the organizer can try a draw (A5). */
@Service
@Transactional
public class RaffleSimulator {

    private final RaffleEntryRepository entries;
    private final CheckinSimulator checkins;
    private final FestivalProperties festival;
    private final Clock clock;

    RaffleSimulator(RaffleEntryRepository entries, CheckinSimulator checkins, FestivalProperties festival,
            Clock clock) {
        this.entries = entries;
        this.checkins = checkins;
        this.festival = festival;
        this.clock = clock;
    }

    /** After the check-ins: every other simulated wallet that isn't in yet. */
    public void simulate() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), festival.zone());
        List<String> wallets = checkins.simulatedWallets();
        List<RaffleEntry> made = new ArrayList<>();
        for (int i = 0; i < wallets.size(); i += 2) {
            if (!entries.existsByWalletId(wallets.get(i))) {
                RaffleEntry entry = new RaffleEntry(wallets.get(i), now, true);
                entry.consent("fan" + (i / 2 + 1) + "@example.com", now);
                made.add(entry);
            }
        }
        entries.saveAll(made);
    }

    public void deleteSimulated() {
        entries.deleteSimulated();
    }
}
