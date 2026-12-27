package dev.jeremydevv.exilesplus.mines;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShimmerOfferTest {
    @Test
    void expiresWithoutPredictingAnotherOffer() {
        MineTimers timers = new MineTimers();
        assertTrue(timers.observeShimmerBoard(List.of("§cRed crystals", "450 shards", "2:33 left"), 1000));
        assertEquals("Red · 2:32", timers.status(MineEvent.SHIMMER, 2000));
        assertEquals("", timers.status(MineEvent.SHIMMER, 154000));
        assertTrue(timers.observeShimmerBoard(List.of("Purple", "1,100 shards", "7m 10s"), 155000));
        assertEquals("Purple · 7:10", timers.status(MineEvent.SHIMMER, 155000));
    }

    @Test
    void rejectsAmbiguousAndImpossibleOffers() {
        MineTimers timers = new MineTimers();
        for (String text : List.of("Red 2:33", "Red 450 shards 7:01", "Blue 450 shards 0:00",
                "Green 750 shards 8:01", "Yellow 400 shards 2:67", "Red and Blue 400 shards 2:33",
                "Red 400 shards 2:31 and 2:33", "Blue 500 shards 4m")) {
            assertFalse(timers.observeShimmerBoard(List.of(text), 1000), text);
        }
    }
}
