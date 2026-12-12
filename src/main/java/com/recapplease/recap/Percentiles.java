package com.recapplease.recap;

import com.recapplease.recap.RecapStats.Values;
import com.recapplease.stats.Anonymity;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Where a fan's stats stand among the other fans', 0 to 100. */
final class Percentiles {

    private Percentiles() {
    }

    /** @param others one per fan */
    static Values of(Values mine, Collection<Values> others) {
        return new Values(of(mine, others, Values::lateNight), of(mine, others, Values::headliners),
                of(mine, others, Values::frontRow), of(mine, others, Values::distance));
    }

    private static Double of(Values mine, Collection<Values> others, Function<Values, Double> stat) {
        Double value = stat.apply(mine);
        List<Double> known = others.stream().map(stat).filter(Objects::nonNull).toList();
        if (value == null || known.isEmpty()) {
            return null;
        }
        long below = known.stream().filter(other -> other < value).count();
        long same = known.stream().filter(other -> other.equals(value)).count();
        // A tie counts as half: when everybody has the same value, everybody is in the middle
        double percentile = 100 * (below + same / 2.0) / known.size();
        return Anonymity.hideIfFew(known.size(), Math.round(percentile * 10) / 10.0);
    }
}
