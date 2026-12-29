package dev.jeremydevv.exilesplus.mines;

import java.util.List;
import org.junit.jupiter.api.Test;

import static dev.jeremydevv.exilesplus.mines.MineEvent.*;
import static org.junit.jupiter.api.Assertions.*;

class MineTimersTest {
    private static final long START = 1_776_211_200_000L;
    private static final long MINUTE = 60_000L;
    private final MineTimers timers = new MineTimers();

    @Test void namedVariableCountdownsExpireAndRepeatedRowsCannotExtendThem() {
        assertTrue(timers.observeSign(List.of("Echo Mine: Echo 7 · Shifts in 2:01"), START));
        assertTrue(timers.observeSign(List.of("Echo Mine: Echo 7 · Shifts in 2:01"), START + MINUTE));
        assertEquals("Echo 7 · 1:01", timers.status(ECHO, START + MINUTE));
        assertEquals("", timers.status(ECHO, START + 121_000));
        assertTrue(timers.observeSign(List.of("Echo Mine: Echo 7 · Shifts in 2:01"), START + 121_000));
        assertEquals("Echo 7 · 2:01", timers.status(ECHO, START + 121_000));
        assertTrue(timers.observeSign(List.of("Shimmer Mines", "Blue closes in 5m"), START));
        assertEquals("Blue · 5:00", timers.status(SHIMMER, START));
        assertFalse(timers.observeSign(List.of("Shimmer Mines: Red closes in 7m"), START));
        assertFalse(timers.observeSign(List.of("Echo Mine: Shifts in 5m"), START));
        assertFalse(timers.observeSign(List.of("Player: Echo Mine: Shifts in 1m"), START));
        assertFalse(timers.observeSign(List.of("Closes in 1m"), START));
        assertEquals("", timers.status(SHIMMER, START + 5 * MINUTE));
    }

    @Test void repeatedAnnouncementsPreserveTheOriginalDeadlineAndAllowNewCycles() {
        assertTrue(timers.observeMessage("Echo Shifted: Echo 1", START));
        assertTrue(timers.observeMessage("Echo Shifted: Echo 1", START + MINUTE));
        assertEquals("Echo 1 · ≤3:00", timers.status(ECHO, START + MINUTE));
        assertTrue(timers.observeMessage("Echo Shifted: Echo 1", START + 4 * MINUTE));
        assertEquals("Echo 1 · ≤4:00", timers.status(ECHO, START + 4 * MINUTE));
        assertTrue(timers.observeMessage("Lakeside Grotto has opened!", START));
        assertTrue(timers.observeMessage("Lakeside Grotto has opened!", START + MINUTE));
        assertEquals("Closes in 29:00", timers.status(LAKESIDE, START + MINUTE));
        assertTrue(timers.observeMessage("Lakeside Grotto has closed!", START + 30 * MINUTE));
        assertTrue(timers.observeMessage("Lakeside Grotto has closed!", START + 31 * MINUTE));
        assertEquals("Opens in 4:29:00", timers.status(LAKESIDE, START + 31 * MINUTE));
    }

    @Test void recoversNamedCountdownsFromPackFormattedItemsAndSigns() {
        assertTrue(timers.observeItem("§eᴇʟᴅᴇʀ ᴍɪɴᴇ ꜱᴄʜᴇᴅᴜʟᴇ", List.of(
                "Lakeside Grotto\ue119ᴏᴘᴇɴꜱ ɪɴ\ue1015m"), START));
        assertEquals("Opens in 5:00", timers.status(LAKESIDE, START));
        assertTrue(timers.observeItem("Millennium Mine", List.of(
                "Millennium Mine: Opens in 2h"), START));
        assertEquals("Opens in 2:00:00", timers.status(MILLENNIUM, START));
        assertFalse(timers.observeItem("Other", List.of("Millennium Mine: Opens in 5m"), START));
        assertFalse(timers.observeSign(List.of("Millennium Mine", "Closes in 61m"), START));
        assertEquals("Opens in 2:00:00", timers.status(MILLENNIUM, START));
        timers.clear();
        assertEquals("", timers.status(MILLENNIUM, START));
    }

    @Test
    void wikiCyclesUseTheirOwnAnchorsAndExactBoundaries() {
        for (MineEvent event : List.of(LAKESIDE, OCEANIC, ANUBIS, MAGMA, WARDEN, DEPTHS)) {
            long cycle = (event == WARDEN || event == DEPTHS ? 540 : 300) * MINUTE;
            assertEquals("Closes in 30:00", timers.status(event, event.startMs + cycle));
            assertEquals("Opens in 0:01", timers.status(event, event.startMs + cycle - 1));
            assertTrue(timers.status(event, event.startMs + 30 * MINUTE).startsWith("Opens in "));
        }
        assertEquals("Closes in 30:00", timers.status(OCEANIC, START + 75 * MINUTE));
        assertEquals("Rotation in 30:00", timers.status(DEADLANDS, START));
        assertEquals("Rotation in 0:01", timers.status(DEADLANDS, START + 30 * MINUTE - 1));
    }

    @Test
    void scheduledAndObservedOpeningsUseTheSamePlainCountdown() {
        assertTrue(timers.putSchedule(LAKESIDE, START, 30, 270));
        long now = START + 300 * MINUTE - 554_000;
        assertEquals("Opens in 9:14", timers.status(LAKESIDE, now));
        assertTrue(timers.observeMessage("Lakeside Grotto opens in 9:14", now));
        assertEquals("Opens in 9:14", timers.status(LAKESIDE, now));
    }

    @Test
    void observedCountdownOverridesWikiUntilExpiryOrDisconnect() {
        assertTrue(timers.putSchedule(LAKESIDE, START - 10 * MINUTE, 30, 270));
        assertFalse(timers.putSchedule(LAKESIDE, START, 30, 0));
        assertTrue(timers.observeItem("Elder Mine Schedule", List.of(
                "Lakeside Grotto: Opens in 5m", "Warden’s Sanctum - Closes in 1:20"), START));
        assertEquals("Opens in 4:59", timers.status(LAKESIDE, START + 1000));
        assertEquals("Closes in 1:20", timers.status(WARDEN, START));
        assertEquals("Closes in 30:00", timers.status(LAKESIDE, START + 5 * MINUTE));
        timers.clear();
        assertEquals("Closes in 20:00", timers.status(LAKESIDE, START));
    }

    @Test
    void namedElderItemAnchorsLaterCyclesWithUpdatedWikiCadence() {
        assertTrue(timers.putSchedule(LAKESIDE, START, 20, 40));
        assertFalse(timers.putSchedule(MILLENNIUM, START, 20, 40));
        assertTrue(timers.observeItem("Lakeside Grotto", List.of("Closes in 10 minutes"), START));
        assertEquals("Opens in 40:00", timers.status(LAKESIDE, START + 10 * MINUTE));
        assertEquals("Closes in 20:00", timers.status(LAKESIDE, START + 110 * MINUTE));
        assertTrue(timers.observeMessage("Lakeside Grotto has closed!", START));
        assertEquals("Opens in 40:00", timers.status(LAKESIDE, START));
    }

    @Test
    void boardOpeningRestoresOnlyWithinTheWeeklyWindowAndExpires() {
        assertTrue(timers.observeMillenniumBoard(List.of("Next opening", "1 day,", "4 hours and", "20 minutes"), START));
        assertEquals("Opens in 1d 04h 20m", timers.status(MILLENNIUM, START));
        assertTrue(timers.observeMillenniumBoard(List.of("36:00:00"), START));
        long opening = START + 36 * 60 * MINUTE;
        assertEquals(opening, timers.millenniumOpening());
        assertEquals("May close in ≤1:00:00", timers.status(MILLENNIUM, opening));
        timers.clear();
        timers.restoreMillenniumOpening(opening, opening + 30 * MINUTE);
        assertEquals("May close in ≤30:00", timers.status(MILLENNIUM, opening + 30 * MINUTE));
        assertEquals("", timers.status(MILLENNIUM, opening + 60 * MINUTE));
        assertTrue(timers.observeMessage("Millennium Mine has closed!", opening + 31 * MINUTE));
        assertNull(timers.millenniumOpening());
        timers.restoreMillenniumOpening(opening, opening + 60 * MINUTE);
        timers.restoreMillenniumOpening(opening, opening - 8 * 24 * 60 * MINUTE);
        assertNull(timers.millenniumOpening());
        assertFalse(timers.observeMillenniumBoard(List.of("Another event", "1h"), START));
        assertFalse(timers.observeMillenniumBoard(List.of("8 days"), START));
        assertFalse(timers.observeMillenniumBoard(List.of("15:60:00"), START));
    }

    @Test
    void variableEventsExpireWithoutPredictingAnotherCycle() {
        assertTrue(timers.observeSign(List.of("Millennium Mine", "Opens in", "2d 4h 20m"), START));
        assertEquals("Opens in 2d 04h 20m", timers.status(MILLENNIUM, START));
        assertTrue(timers.observeMessage("Millennium Mine is now open!", START));
        assertEquals("Closes within 59:59", timers.status(MILLENNIUM, START + 1000));
        assertEquals("", timers.status(MILLENNIUM, START + 60 * MINUTE));
        assertTrue(timers.observeMessage("Echo Shifted: Echo 16", START));
        assertEquals("Echo 16 · ≤4:00", timers.status(ECHO, START));
        assertEquals("", timers.status(ECHO, START + 4 * MINUTE));
        for (MineEvent event : List.of(DELVE, MUTATION, SHIMMER, ENIGMA)) {
            assertEquals("", timers.status(event, START));
        }
    }

    @Test
    void rejectsUnrelatedOrImpossibleObservations() {
        assertFalse(timers.observeItem("Other", List.of("Lakeside Grotto: Opens in 5m"), START));
        assertFalse(timers.observeMessage("Echo Shifted: Echo 17", START));
        assertFalse(timers.observeMessage("Player: Lakeside Grotto has opened!", START));
        assertFalse(timers.observeMessage("Lakeside Grotto closes in 31m", START));
        assertFalse(timers.observeSign(List.of("Millennium Mine", "Opens in 8d"), START));
        assertFalse(timers.observeSign(List.of("Millennium Mine", "Opens in 0:99"), START));
        assertFalse(timers.observeSign(List.of("Millennium Mine", "Opens in 10m maybe"), START));
        assertEquals("", timers.status(MILLENNIUM, START));
    }
}
