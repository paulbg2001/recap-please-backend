package com.recapplease.raffle;

import com.recapplease.account.DemoAccounts;
import com.recapplease.checkin.CheckinService;
import com.recapplease.checkin.RaffleStatus;
import com.recapplease.checkin.WalletView;
import com.recapplease.lineup.FestivalProperties;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Entering the raffle and drawing it. Tickets are the wallet's tokens at the moment of the draw, never spent. */
@Service
class RaffleService implements RaffleStatus {

    /** A generated seed stays exact in a browser's numbers, so the organizer can type it back. */
    private static final long SEED_BOUND = 1L << 53;

    /** A winner as kept in the draw's JSON. */
    record StoredWinner(long prizeId, String prize, String walletId, int tickets) {
    }

    private final PrizeRepository prizes;
    private final RaffleSettingsRepository settings;
    private final RaffleEntryRepository entries;
    private final RaffleDrawRepository draws;
    private final CheckinService checkins;
    private final FestivalProperties festival;
    private final Clock clock;
    private final JsonMapper json;
    private final SecureRandom seeds = new SecureRandom();

    RaffleService(PrizeRepository prizes, RaffleSettingsRepository settings, RaffleEntryRepository entries,
            RaffleDrawRepository draws, CheckinService checkins, FestivalProperties festival, Clock clock,
            JsonMapper json) {
        this.prizes = prizes;
        this.settings = settings;
        this.entries = entries;
        this.draws = draws;
        this.checkins = checkins;
        this.festival = festival;
        this.clock = clock;
        this.json = json;
    }

    @Override
    public boolean entered(String walletId) {
        return entries.existsByWalletId(walletId);
    }

    RaffleView view() {
        RaffleSettings current = settings();
        List<RaffleDrawer.Entry> urn = urn();
        List<RaffleView.PublicPrize> shown = prizes.findAllByOrderBySortAscIdAsc().stream().filter(Prize::isActive)
                .map(RaffleView.PublicPrize::of).toList();
        return new RaffleView(current.isOpenAt(now()), current.getClosesAt(), shown,
                urn.stream().mapToLong(RaffleDrawer.Entry::tickets).sum(), urn.size());
    }

    RaffleSettings settings() {
        return settings.findById(RaffleSettings.ID).orElseGet(() -> new RaffleSettings(false, null));
    }

    RaffleSettings configure(boolean open, LocalDateTime closesAt) {
        return settings.save(new RaffleSettings(open, closesAt));
    }

    /**
     * Once per wallet; asking again changes the email. subject: from the token. A wallet entered by an account is
     * linked to it, so that nobody else who learns the id can redirect its prize.
     */
    WalletView enter(String walletId, String email, String subject) {
        if (!settings().isOpenAt(now())) {
            throw conflict("RAFFLE_CLOSED");
        }
        if (checkins.wallet(walletId).total() <= 0) {
            throw conflict("NO_TOKENS");
        }
        String account = DemoAccounts.find(subject).map(a -> a.id()).orElse(null);
        try {
            save(walletId, email, account);
        } catch (DataIntegrityViolationException e) {
            // Two first requests at once: the other one made the row, this one updates it
            save(walletId, email, account);
        }
        return checkins.wallet(walletId);
    }

    private void save(String walletId, String email, String account) {
        RaffleEntry entry = entries.findByWalletId(walletId)
                .orElseGet(() -> new RaffleEntry(walletId, now(), false));
        if (entry.getAccountId() != null && !entry.getAccountId().equals(account)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This wallet belongs to another account");
        }
        entry.consent(email, now());
        if (account != null) {
            entry.link(account);
        }
        entries.saveAndFlush(entry);
    }

    @Transactional
    DrawView draw(Long wanted) {
        List<Prize> active = prizes.findAllByOrderBySortAscIdAsc().stream().filter(Prize::isActive).toList();
        if (active.isEmpty()) {
            throw conflict("NO_PRIZES");
        }
        List<RaffleDrawer.Entry> urn = urn();
        if (urn.isEmpty()) {
            throw conflict("NO_ENTRANTS");
        }
        long seed = wanted != null ? wanted : seeds.nextLong(SEED_BOUND);
        Map<Long, Prize> byId = active.stream().collect(Collectors.toMap(Prize::getId, Function.identity()));
        List<StoredWinner> winners = RaffleDrawer.draw(urn, active.stream()
                        .map(p -> new RaffleDrawer.PrizeUnits(p.getId(), p.getQuantity())).toList(), seed).stream()
                .map(w -> new StoredWinner(w.prizeId(), byId.get(w.prizeId()).getName(), w.walletId(), w.tickets()))
                .toList();
        RaffleDraw draw = draws.save(new RaffleDraw(now(), seed,
                urn.stream().mapToLong(RaffleDrawer.Entry::tickets).sum(), urn.size(), json.writeValueAsString(winners)));
        return view(draw, emails());
    }

    List<DrawView> history() {
        Map<String, String> emails = emails();
        return draws.findAllByOrderByIdDesc().stream().map(d -> view(d, emails)).toList();
    }

    /** The only place where whole emails leave the server: the organizer has to write to the winners. */
    String winnersCsv(long drawId) {
        RaffleDraw draw = draws.findById(drawId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such draw"));
        Map<String, String> emails = emails();
        StringBuilder csv = new StringBuilder("prize,wallet_id,tickets,email\r\n");
        winners(draw).forEach(w -> csv.append(Csv.cell(w.prize())).append(',').append(w.walletId()).append(',')
                .append(w.tickets()).append(',').append(Csv.cell(emails.getOrDefault(w.walletId(), ""))).append("\r\n"));
        return csv.toString();
    }

    private DrawView view(RaffleDraw draw, Map<String, String> emails) {
        return new DrawView(draw.getId(), draw.getAt(), draw.getSeed(), draw.getTicketsTotal(), draw.getEntrants(),
                winners(draw).stream().map(w -> new DrawView.Winner(w.prizeId(), w.prize(), w.walletId(), w.tickets(),
                        Emails.mask(emails.get(w.walletId())))).toList());
    }

    private List<StoredWinner> winners(RaffleDraw draw) {
        return json.readValue(draw.getWinners(), new TypeReference<List<StoredWinner>>() {
        });
    }

    private Map<String, String> emails() {
        return entries.findAll().stream().collect(Collectors.toMap(RaffleEntry::getWalletId, RaffleEntry::getEmail));
    }

    /** The entered wallets with their tickets now; one without tokens has no chance and isn't counted. */
    private List<RaffleDrawer.Entry> urn() {
        Map<String, Integer> tokens = checkins.totals();
        return entries.findAll().stream()
                .map(e -> new RaffleDrawer.Entry(e.getWalletId(), tokens.getOrDefault(e.getWalletId(), 0)))
                .filter(e -> e.tickets() > 0).toList();
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), festival.zone());
    }

    private static ResponseStatusException conflict(String code) {
        return new ResponseStatusException(HttpStatus.CONFLICT, code);
    }
}
