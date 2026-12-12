package com.recapplease.raffle;

import static org.assertj.core.api.Assertions.assertThat;

import com.recapplease.raffle.RaffleDrawer.Entry;
import com.recapplease.raffle.RaffleDrawer.PrizeUnits;
import com.recapplease.raffle.RaffleDrawer.Winner;
import java.util.List;
import org.junit.jupiter.api.Test;

class RaffleDrawerTest {

    static final List<Entry> FANS = List.of(new Entry("a", 30), new Entry("b", 60), new Entry("c", 90),
            new Entry("d", 120), new Entry("e", 0));

    @Test
    void theSameSeedOnTheSameDataGivesTheSameWinnersInAnyOrder() {
        List<PrizeUnits> prizes = List.of(new PrizeUnits(1, 1), new PrizeUnits(2, 2));
        List<Winner> first = RaffleDrawer.draw(FANS, prizes, 7);

        assertThat(RaffleDrawer.draw(FANS.reversed(), prizes, 7)).isEqualTo(first);
        assertThat(first).extracting(Winner::prizeId).containsExactly(1L, 2L, 2L);
    }

    @Test
    void nobodyWinsTwiceAndAWalletWithoutTicketsNeverWins() {
        for (long seed = 0; seed < 200; seed++) {
            List<Winner> winners = RaffleDrawer.draw(FANS, List.of(new PrizeUnits(1, 10)), seed);

            assertThat(winners).extracting(Winner::walletId).containsExactlyInAnyOrder("a", "b", "c", "d");
        }
    }

    @Test
    void chancesAreProportionalToTickets() {
        List<Entry> two = List.of(new Entry("big", 100), new Entry("small", 10));
        int big = 0;
        for (long seed = 0; seed < 10_000; seed++) {
            if (RaffleDrawer.draw(two, List.of(new PrizeUnits(1, 1)), seed).getFirst().walletId().equals("big")) {
                big++;
            }
        }
        assertThat(big / (double) (10_000 - big)).isBetween(8.5, 11.5);
    }

    @Test
    void masksEmailsAndDefusesSpreadsheetFormulas() {
        assertThat(Emails.mask("andrei@gmail.com")).isEqualTo("an***@gmail.com");
        assertThat(Emails.mask("an@x.ro")).isEqualTo("a***@x.ro");
        assertThat(Csv.cell("=1+1")).isEqualTo("\"'=1+1\"");
        assertThat(Csv.cell("a \"b\"")).isEqualTo("\"a \"\"b\"\"\"");
    }
}
