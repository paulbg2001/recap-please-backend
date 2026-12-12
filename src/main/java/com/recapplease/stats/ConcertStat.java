package com.recapplease.stats;

import com.recapplease.lineup.SlotView;

/** Audience of one set. fans and avgMinutes are null below the anonymity threshold. */
record ConcertStat(SlotView slot, Integer fans, Integer avgMinutes, Double rating, int ratings) {
}
