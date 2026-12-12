package com.recapplease.stats;

import com.recapplease.recap.PersonaKey;
import java.util.List;

/**
 * How common each persona is among real recaps. personas is null below the anonymity threshold. The total is not
 * published: together with the percentages it would give exact counts away.
 */
record PersonaStats(List<Share> personas) {

    /** percent is null when fewer recaps than the anonymity threshold have this persona. */
    record Share(PersonaKey key, Integer percent) {
    }
}
