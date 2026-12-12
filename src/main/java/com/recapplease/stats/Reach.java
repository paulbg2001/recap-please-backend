package com.recapplease.stats;

/** Festival-wide totals. estimatedViews is an estimate: shares × app.views-per-share. */
record Reach(long recaps, long shares, long linkVisits, long ticketClicks, long estimatedViews, long presaleShown,
        long presaleUsed, long aftermovieOptIns) {
}
