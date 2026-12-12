package com.recapplease.stats;

/** The only place that decides when a statistic is hidden. */
public final class Anonymity {

    /** In a smaller group, a number could point to one person. */
    static final int MIN_FANS = 10;

    private Anonymity() {
    }

    /** A value computed from this many distinct fans, or null when they are too few. */
    public static <T> T hideIfFew(long fans, T value) {
        return fans < MIN_FANS ? null : value;
    }
}
