package com.recapplease.stats;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The three numbers on top of the activations page (M7). Wallets are counted once across all places, which the
 * per-activation rows can't give. null = under the anonymity threshold.
 */
record ActivationTotals(Integer checkinsToday, Integer wallets, Integer tokens) {

    /** today: the festival day now, noon to noon like a festival night. */
    static ActivationTotals of(List<ActivationStat.Visit> visits, LocalDate today) {
        Set<String> wallets = new HashSet<>();
        Set<String> walletsToday = new HashSet<>();
        int checkinsToday = 0;
        int tokens = 0;
        for (ActivationStat.Visit visit : visits) {
            wallets.add(visit.walletId());
            tokens += visit.tokens();
            if (festivalDay(visit.at()).equals(today)) {
                walletsToday.add(visit.walletId());
                checkinsToday++;
            }
        }
        return new ActivationTotals(Anonymity.hideIfFew(walletsToday.size(), checkinsToday),
                Anonymity.hideIfFew(wallets.size(), wallets.size()), Anonymity.hideIfFew(wallets.size(), tokens));
    }

    /** The same day as a check-in's festival_day (CheckinRules). */
    static LocalDate festivalDay(LocalDateTime at) {
        return at.minusHours(12).toLocalDate();
    }
}
