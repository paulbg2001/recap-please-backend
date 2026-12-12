package com.recapplease.recap;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** The fan whose festival looked most like this one's: the sets both saw, out of all the sets either saw. */
final class Twins {

    /** Until the next restart. Keeps a twin's number from being traced back to their account. */
    private static final String SALT = UUID.randomUUID().toString();
    private static final int NUMBERS = 90_000;
    private static final int FIRST_NUMBER = 10_000;

    private Twins() {
    }

    /** Never says who it is. overlap: 0 to 1. */
    record Nearest(String anonId, double overlap, int sharedSets) {
    }

    /** compared: how many fans there were to compare with; null when this fan doesn't share stats. nearest: null when nobody saw a set in common. */
    record Search(Integer compared, Nearest nearest) {

        static final Search PRIVATE = new Search(null, null);
    }

    /** @param others account → the sets they saw */
    static Search find(Collection<Long> mine, Map<String, Set<Long>> others) {
        Nearest best = null;
        for (Map.Entry<String, Set<Long>> other : others.entrySet()) {
            Set<Long> shared = new HashSet<>(mine);
            shared.retainAll(other.getValue());
            if (shared.isEmpty()) {
                continue;
            }
            Set<Long> all = new HashSet<>(mine);
            all.addAll(other.getValue());
            double overlap = (double) shared.size() / all.size();
            if (best == null || overlap > best.overlap()
                    || overlap == best.overlap() && shared.size() > best.sharedSets()) {
                best = new Nearest(anonId(other.getKey()), overlap, shared.size());
            }
        }
        return new Search(others.size(), best);
    }

    private static String anonId(String account) {
        return "#" + (FIRST_NUMBER + Math.floorMod(Objects.hash(SALT, account), NUMBERS));
    }
}
