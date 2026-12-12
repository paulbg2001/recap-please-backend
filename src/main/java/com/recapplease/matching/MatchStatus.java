package com.recapplease.matching;

public enum MatchStatus {
    /** Time and GPS both point to one set. */
    MATCHED_GPS,
    /** No GPS, but only one set was playing at that time. */
    MATCHED_TIME,
    /** No GPS and several sets were playing: the fan picks one. */
    AMBIGUOUS,
    /** GPS says the photo was taken away from every stage playing at that time. */
    AWAY_FROM_STAGES,
    /** Nothing was playing at that time. */
    NO_SET_AT_THAT_TIME,
    /** The photo has no capture time, so it can't be placed. */
    NO_TIME
}
