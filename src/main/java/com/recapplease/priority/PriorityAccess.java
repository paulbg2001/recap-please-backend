package com.recapplease.priority;

import com.recapplease.account.DemoAccounts;
import com.recapplease.lineup.FestivalProperties;
import com.recapplease.recap.RecapService;
import com.recapplease.settings.RecapSettingsService;
import com.recapplease.settings.RecapSettingsView;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Next year's tickets a day before everyone else, at the same price, for fans with a recap. A friend gets the same by
 * making their own. Only for accounts: anyone can be a new guest as often as they like.
 */
@Service
class PriorityAccess {

    static final Duration HEAD_START = Duration.ofHours(24);
    /** Without the letters and digits people mix up. */
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    /** opensAt: from when the code works. salesOpenAt: when everybody can buy. Festival time. */
    record Access(String code, LocalDateTime opensAt, LocalDateTime salesOpenAt, boolean used) {
    }

    private final PriorityCodeRepository codes;
    private final RecapService recaps;
    private final FestivalProperties festival;
    private final Clock clock;
    /** The sale date and the on/off switch, from /admin. */
    private final RecapSettingsService settings;
    private final SecureRandom random = new SecureRandom();

    PriorityAccess(PriorityCodeRepository codes, RecapService recaps, FestivalProperties festival, Clock clock,
            RecapSettingsService settings) {
        this.codes = codes;
        this.recaps = recaps;
        this.festival = festival;
        this.clock = clock;
        this.settings = settings;
    }

    /** The account's code, always the same one. */
    Access of(String account) {
        LocalDateTime sales = sales();
        if (DemoAccounts.find(account).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Log in with your Beach, Please! account");
        }
        if (!recaps.hasRecap(account)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Make your recap first");
        }
        PriorityCode code = codes.findByAccount(account).orElseGet(() -> create(account));
        return new Access(code.getCode(), sales.minus(HEAD_START), sales, code.getUsedAt() != null);
    }

    /** At the ticket shop. Works once, in the day before the general sale. */
    @Transactional
    public void use(String typed) {
        LocalDateTime sales = sales();
        String code = typed.strip().toUpperCase(Locale.ROOT);
        if (!codes.existsByCode(code)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown code");
        }
        LocalDateTime now = now();
        if (now.isBefore(sales.minus(HEAD_START))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Priority access opens at " + sales.minus(HEAD_START));
        }
        if (!now.isBefore(sales)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The general sale is open: no code needed");
        }
        if (codes.use(code, now) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This code was already used");
        }
    }

    private PriorityCode create(String account) {
        String code = random.ints(PriorityCode.LENGTH, 0, ALPHABET.length())
                .mapToObj(i -> String.valueOf(ALPHABET.charAt(i))).collect(Collectors.joining());
        try {
            return codes.saveAndFlush(new PriorityCode(account, code, now()));
        } catch (DataIntegrityViolationException e) {
            // Two requests at once: the other one made it
            return codes.findByAccount(account).orElseThrow(() -> e);
        }
    }

    private LocalDateTime sales() {
        RecapSettingsView now = settings.current();
        if (!now.priorityAccess() || now.ticketsOnSaleAt() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The ticket sale is not announced yet");
        }
        return now.ticketsOnSaleAt();
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), festival.zone());
    }
}
