package com.recapplease.checkin;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Check-ins of simulated fans, so that the organizer's pages have data (A5). Same seed, same check-ins. */
@Service
@Transactional
public class CheckinSimulator {

    private static final int CHECKIN_PERCENT = 40;
    private static final int MAX_PER_FAN = 5;
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private record Visit(Stage place, int night) {
    }

    private record Span(LocalDateTime from, LocalDateTime to) {
        long seconds() {
            return Math.max(0, Duration.between(from, to).toSeconds());
        }
    }

    private final CheckinRepository checkins;
    private final StageRepository stages;
    private final FestivalProperties festival;

    CheckinSimulator(CheckinRepository checkins, StageRepository stages, FestivalProperties festival) {
        this.checkins = checkins;
        this.stages = stages;
        this.festival = festival;
    }

    public void simulate(int fans, long seed) {
        List<Visit> possible = new ArrayList<>();
        stages.findAll(Sort.by("name")).stream().filter(CheckinService::givesTokens).forEach(place -> {
            for (int night = 1; night <= festival.nights(); night++) {
                possible.add(new Visit(place, night));
            }
        });
        if (possible.isEmpty()) {
            return;
        }
        List<Checkin> made = new ArrayList<>();
        for (int index = 0; index < fans; index++) {
            SplittableRandom random = new SplittableRandom(seed * 1_000_003 + index);
            if (random.nextInt(100) >= CHECKIN_PERCENT) {
                continue;
            }
            StringBuilder wallet = new StringBuilder();
            random.ints(12, 0, ALPHABET.length()).forEach(i -> wallet.append(ALPHABET.charAt(i)));
            List<Visit> left = new ArrayList<>(possible);
            for (int n = 1 + random.nextInt(MAX_PER_FAN); n > 0 && !left.isEmpty(); n--) {
                Visit visit = left.remove(random.nextInt(left.size()));
                made.add(new Checkin(wallet.toString(), visit.place().getId(), visit.place().getTokens(),
                        openMoment(visit, random), true));
            }
        }
        checkins.saveAll(made);
    }

    public List<String> simulatedWallets() {
        return checkins.simulatedWallets();
    }

    public void deleteSimulated() {
        checkins.deleteSimulated();
    }

    /** A random moment of that festival day when the place is open. */
    private LocalDateTime openMoment(Visit visit, SplittableRandom random) {
        LocalDate day = festival.firstDay().plusDays(visit.night() - 1);
        Span wholeDay = new Span(day.atTime(12, 0), day.plusDays(1).atTime(12, 0));
        Stage place = visit.place();
        List<Span> open = new ArrayList<>();
        if (place.getOpensAt() == null) {
            // Always open, but fans sleep in the morning
            open.add(new Span(wholeDay.from(), day.plusDays(1).atTime(2, 0)));
        } else {
            for (int shift = -1; shift <= 1; shift++) {
                LocalDateTime from = day.plusDays(shift).atTime(place.getOpensAt());
                LocalDateTime to = day.plusDays(shift).atTime(place.getClosesAt());
                if (!to.isAfter(from)) {
                    to = to.plusDays(1);
                }
                Span span = new Span(from.isAfter(wholeDay.from()) ? from : wholeDay.from(),
                        to.isBefore(wholeDay.to()) ? to : wholeDay.to());
                if (span.seconds() > 0) {
                    open.add(span);
                }
            }
        }
        long roll = random.nextLong(open.stream().mapToLong(Span::seconds).sum());
        for (Span span : open) {
            if (roll < span.seconds()) {
                return span.from().plusSeconds(roll);
            }
            roll -= span.seconds();
        }
        throw new IllegalStateException("No open moment");
    }
}
