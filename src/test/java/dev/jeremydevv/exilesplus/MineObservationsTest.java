package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.mines.MineTimers;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MineObservationsTest {
    @Test void scheduleCanReturnToAnEarlierValueAfterTheSlotClears() {
        var reader = new MineObservations();
        var timers = new MineTimers();
        var page = java.util.Map.of(3, java.util.List.of("Millennium Mine", "Opens in 5m"));
        reader.observeSchedule(timers, page, 1_000);
        assertEquals(301_000L, timers.millenniumOpening().longValue());
        reader.observeSchedule(timers, page, 302_000);
        assertEquals(301_000L, timers.millenniumOpening().longValue());
        reader.observeSchedule(timers, java.util.Map.of(), 303_000);
        reader.observeSchedule(timers, page, 304_000);
        assertEquals(604_000L, timers.millenniumOpening().longValue());
    }

    @Test void unchangedCountdownCannotKeepExtendingItsOwnDeadline() {
        var reader = new MineObservations();
        var timers = new MineTimers();
        var visible = Set.of("Millennium Mine: Opens in 5m", "Balance 500");
        reader.observeRows(timers, visible, 1_000);
        assertEquals(301_000L, timers.millenniumOpening().longValue());
        reader.observeRows(timers, visible, 3_000);
        assertEquals(301_000L, timers.millenniumOpening().longValue());
        reader.observeRows(timers, Set.of("Millennium Mine: Opens in 3m"), 4_000);
        assertEquals("Opens in 3:00", timers.status(MineEvent.MILLENNIUM, 4_000));
        reader.reset();
        reader.observeRows(timers, visible, 5_000);
        assertEquals(305_000L, timers.millenniumOpening().longValue());
    }
}
