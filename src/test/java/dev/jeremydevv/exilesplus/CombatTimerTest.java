package dev.jeremydevv.exilesplus;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatTimerTest {
    @Test void onlyHitsInvolvingTheLocalPlayerCount() {
        assertTrue(CombatTimer.involvesPlayer(10, 11, 10, false));
        assertTrue(CombatTimer.involvesPlayer(10, 10, 11, false));
        assertTrue(CombatTimer.involvesPlayer(10, 10, -1, true));
        assertFalse(CombatTimer.involvesPlayer(10, 10, 10, false));
        assertFalse(CombatTimer.involvesPlayer(10, 11, 12, false));
        assertFalse(CombatTimer.involvesPlayer(10, 10, -1, false));
        assertFalse(CombatTimer.involvesPlayer(10, -1, 10, false));
    }

    @Test void countsFromFifteenRefreshesOnAnotherHitAndClearsOnExit() {
        var timer = new CombatTimer();
        assertEquals(0, timer.seconds(10));
        timer.hit(200);
        assertEquals(15, timer.seconds(1199));
        assertEquals(14, timer.seconds(1200));
        timer.hit(5000);
        assertEquals(15, timer.seconds(5000));
        assertEquals(1, timer.seconds(19999));
        assertEquals(0, timer.seconds(20000));
        timer.hit(21000);
        timer.clear();
        assertEquals(0, timer.seconds(21000));
    }

    private static int glyph(int font, int codePoint) {
        var resource = new FontDescription.Resource(Identifier.fromNamespaceAndPath("minebounds", "hud_glyphs_" + font));
        return CombatHud.signals(Component.literal(Character.toString(codePoint)).withStyle(s -> s.withFont(resource)));
    }

    @Test void inspectedMobRequiresTheGestureForTheEquippedWeapon() {
        int mob = glyph(7, 0xf0672), melee = glyph(6, 0xefce), magic = glyph(7, 0xf0458), ranged = glyph(7, 0xf026f);
        var hud = new CombatHud();
        int idle = hud.gestures(3, 0, false);
        int swing = hud.gestures(3, 1, false);
        int use = hud.gestures(3, 1, true);
        int release = hud.gestures(3, 1, false);
        assertFalse(CombatHud.engaged(mob | melee, idle));
        assertFalse(CombatHud.engaged(melee, swing));
        assertFalse(CombatHud.engaged(mob, swing));
        assertTrue(CombatHud.engaged(mob | melee, swing));
        assertFalse(CombatHud.engaged(mob | magic, swing));
        assertTrue(CombatHud.engaged(mob | magic, use));
        assertFalse(CombatHud.engaged(mob | ranged, use));
        assertTrue(CombatHud.engaged(glyph(8, 0xf06b8) | ranged, release));
        assertEquals(0, glyph(4, 0xf0672));
        hud.reset(1);
        hud.gestures(3, 1, true);
        assertEquals(0, hud.gestures(3, 1, false));
    }
}
