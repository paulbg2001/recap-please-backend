package com.recapplease.stats;

import com.recapplease.recap.PersonaKey;
import com.recapplease.recap.RecapEventType;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Reads the statistics tables, always limited to recaps whose fan shares stats. Simulated ones count too, except for personas(). */
@Repository
class StatsQueries {

    /** Exact numbers: they go through {@link Anonymity} before leaving this package. */
    record Audience(long slotId, long fans, double avgMinutes) {
    }

    record EventCount(RecapEventType type, long count) {
    }

    record PersonaCount(PersonaKey persona, long recaps) {
    }

    private final EntityManager entityManager;

    StatsQueries(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    List<Audience> audiences() {
        return entityManager.createQuery("""
                select c.slotId, count(distinct c.recapId), avg(c.minutes)
                from RecapConcert c join SavedRecap r on r.id = c.recapId
                where r.shareStats = true
                group by c.slotId""", Audience.class).getResultList();
    }

    List<Heatmap.Presence> presences(List<Long> stageIds) {
        return entityManager.createQuery("""
                select p.recapId, p.stageId, p.at
                from RecapPresence p join SavedRecap r on r.id = p.recapId
                where r.shareStats = true and p.stageId in :stageIds""", Heatmap.Presence.class)
                .setParameter("stageIds", stageIds).getResultList();
    }

    /** Check-ins are not tied to a recap, so they have no shareStats to check. */
    List<ActivationStat.Visit> visits() {
        return entityManager.createQuery("select c.placeId, c.walletId, c.tokens, c.at from Checkin c",
                ActivationStat.Visit.class).getResultList();
    }

    /** Fans see these, so only real recaps count. */
    List<PersonaCount> personas() {
        return entityManager.createQuery("""
                select r.persona, count(r)
                from SavedRecap r
                where r.shareStats = true and r.simulated = false
                group by r.persona""", PersonaCount.class).getResultList();
    }

    long recaps() {
        return entityManager.createQuery("select count(r) from SavedRecap r where r.shareStats = true", Long.class)
                .getSingleResult();
    }

    /** Priority codes used at the ticket shop. A count, so nothing about anyone. */
    long usedPriorityCodes() {
        return entityManager.createQuery("select count(p) from PriorityCode p where p.usedAt is not null", Long.class)
                .getSingleResult();
    }

    List<EventCount> events() {
        return entityManager.createQuery("""
                select e.type, count(e)
                from RecapEvent e join SavedRecap r on r.id = e.recapId
                where r.shareStats = true
                group by e.type""", EventCount.class).getResultList();
    }
}
