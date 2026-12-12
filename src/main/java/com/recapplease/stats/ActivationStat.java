package com.recapplease.stats;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One place that gives tokens. null = under the anonymity threshold. byHour: check-ins per hour, 0..23. */
record ActivationStat(long placeId, String name, String sponsor, Integer checkins, Integer wallets, Integer tokens,
        List<Integer> byHour) {

    record Visit(long placeId, String walletId, int tokens, LocalDateTime at) {
    }

    static ActivationStat of(long placeId, String name, String sponsor, List<Visit> visits) {
        Set<String> wallets = new HashSet<>();
        List<Set<String>> walletsByHour = new ArrayList<>();
        int[] checkinsByHour = new int[24];
        for (int hour = 0; hour < 24; hour++) {
            walletsByHour.add(new HashSet<>());
        }
        int tokens = 0;
        for (Visit visit : visits) {
            int hour = visit.at().getHour();
            wallets.add(visit.walletId());
            walletsByHour.get(hour).add(visit.walletId());
            checkinsByHour[hour]++;
            tokens += visit.tokens();
        }
        List<Integer> byHour = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            // Each hour is a group of its own
            byHour.add(Anonymity.hideIfFew(walletsByHour.get(hour).size(), checkinsByHour[hour]));
        }
        int fans = wallets.size();
        return new ActivationStat(placeId, name, sponsor, Anonymity.hideIfFew(fans, visits.size()),
                Anonymity.hideIfFew(fans, fans), Anonymity.hideIfFew(fans, tokens), byHour);
    }
}
