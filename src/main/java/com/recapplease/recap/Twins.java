package com.recapplease.recap;

import com.recapplease.fan.FanProfiles;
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

    /** The fan found. Stays in the server: what leaves it is {@link Nearest}. */
    record Match(String account, double overlap, int sharedSets) {
    }

    /**
     * Never says who it is. overlap: 0 to 1. waved: this fan said hi; wavedBack: the other one did. connected: both did,
     * or one accepted the other's; only then contact: the other's Instagram or TikTok, null if they gave none.
     */
    record Nearest(String anonId, double overlap, int sharedSets, boolean waved, boolean wavedBack, boolean connected,
            FanProfiles.Contact contact) {

        static Nearest of(Match match, boolean waved, boolean wavedBack, boolean connected, FanProfiles.Contact contact) {
            return new Nearest(Twins.anonId(match.account()), match.overlap(), match.sharedSets(), waved, wavedBack,
                    connected, connected ? contact : null);
        }
    }

    /**
     * compared: how many fans there were to compare with; null when this fan doesn't share stats.
     * nearest: null when nobody saw a set in common. waves: how many fans said hi to this one, the nearest or not.
     */
    record Search(Integer compared, Nearest nearest, int waves) {

        static final Search PRIVATE = new Search(null, null, 0);
    }

    /** Null when nobody saw a set in common. others: account → the sets they saw. */
    static Match find(Collection<Long> mine, Map<String, Set<Long>> others) {
        Match best = null;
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
                best = new Match(other.getKey(), overlap, shared.size());
            }
        }
        return best;
    }

    static String anonId(String account) {
        return "#" + (FIRST_NUMBER + Math.floorMod(Objects.hash(SALT, account), NUMBERS));
    }
}
