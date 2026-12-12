package com.recapplease.checkin;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import com.recapplease.lineup.StageType;
import com.recapplease.matching.PhotoMatcher;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** The server decides, not the phone: its clock, and the distance to the place. */
@Service
public class CheckinService {

    /** Far more than a fan can walk through: stops a script from emptying every stand. */
    static final int MAX_PER_DAY = 30;

    private final CheckinRepository checkins;
    private final StageRepository stages;
    private final FestivalProperties festival;
    private final Clock clock;
    private final ObjectProvider<RaffleStatus> raffle;

    /** The raffle is looked up late: it reads wallets from here too. */
    CheckinService(CheckinRepository checkins, StageRepository stages, FestivalProperties festival, Clock clock,
            ObjectProvider<RaffleStatus> raffle) {
        this.checkins = checkins;
        this.stages = stages;
        this.festival = festival;
        this.clock = clock;
        this.raffle = raffle;
    }

    /** Not one transaction: two requests at once are settled by the unique constraint. */
    CheckinResult checkIn(CheckinRequest request) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), festival.zone());
        String wallet = request.walletId();
        Stage place = stages.findById(request.placeId()).filter(CheckinService::givesTokens).orElse(null);
        if (place == null) {
            return refused(CheckinStatus.INACTIVE, wallet);
        }
        if (!festival.isDuring(now)) {
            return refused(CheckinStatus.NOT_FESTIVAL, wallet);
        }
        if (!CheckinRules.isOpen(place.getOpensAt(), place.getClosesAt(), now.toLocalTime())) {
            return refused(CheckinStatus.CLOSED, wallet);
        }
        if (!CheckinRules.isAccurate(request.accuracyMeters())) {
            return refused(CheckinStatus.INACCURATE, wallet);
        }
        double distance = PhotoMatcher.haversineMeters(place.getLat(), place.getLng(), request.lat(), request.lng());
        if (!CheckinRules.isClose(distance, place.getRadiusMeters(), request.accuracyMeters())) {
            return new CheckinResult(CheckinStatus.TOO_FAR, 0, (int) Math.round(distance), wallet(wallet));
        }
        LocalDate day = CheckinRules.festivalDay(now);
        if (checkins.existsByWalletIdAndPlaceIdAndFestivalDay(wallet, place.getId(), day)) {
            return refused(CheckinStatus.ALREADY_TODAY, wallet);
        }
        if (checkins.countByWalletIdAndFestivalDay(wallet, day) >= MAX_PER_DAY) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many check-ins today");
        }
        try {
            checkins.saveAndFlush(new Checkin(wallet, place.getId(), place.getTokens(), now, false));
        } catch (DataIntegrityViolationException e) {
            return refused(CheckinStatus.ALREADY_TODAY, wallet);
        }
        return new CheckinResult(CheckinStatus.OK, place.getTokens(), null, wallet(wallet));
    }

    /** An unknown id is an empty wallet: it appears with the first check-in. */
    public WalletView wallet(String id) {
        List<Checkin> earned = checkins.findByWalletIdOrderByAtAscIdAsc(id);
        Map<Long, Stage> places = stages.findAllById(earned.stream().map(Checkin::getPlaceId).distinct().toList())
                .stream().collect(Collectors.toMap(Stage::getId, Function.identity()));
        List<WalletView.Item> items = earned.stream().map(c -> {
            Stage place = places.get(c.getPlaceId());
            return new WalletView.Item(c.getPlaceId(), place == null ? "Removed place" : place.getName(),
                    c.getTokens(), c.getAt(), festival.nightOf(c.getAt()));
        }).toList();
        return new WalletView(id, items.stream().mapToInt(WalletView.Item::tokens).sum(), items,
                new WalletView.Raffle(raffle.getObject().entered(id)));
    }

    /** Tokens of every wallet that has any: the raffle's tickets. */
    public Map<String, Integer> totals() {
        return checkins.totals().stream()
                .collect(Collectors.toMap(CheckinRepository.Total::walletId, t -> (int) t.tokens()));
    }

    static boolean givesTokens(Stage place) {
        return place.getType() != StageType.STAGE && place.isActive()
                && place.getTokens() != null && place.getTokens() > 0;
    }

    private CheckinResult refused(CheckinStatus status, String wallet) {
        return new CheckinResult(status, 0, null, wallet(wallet));
    }
}
