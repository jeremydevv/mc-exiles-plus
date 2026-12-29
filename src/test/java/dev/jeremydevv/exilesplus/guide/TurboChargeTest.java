package dev.jeremydevv.exilesplus.guide;

import java.nio.file.Path;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TurboChargeTest {
    @TempDir Path directory;
    private long miningPress;
    private boolean miningBlock;
    private TurboCharge charge = new TurboCharge(0);
    private StylePreferences styles;

    @BeforeEach void loadPreferences() {
        styles = new StylePreferences(directory);
        styles.sync();
    }

    private void poll(List<Component> bars, long nowMs) {
        charge.poll(bars, nowMs, styles, miningPress, miningBlock);
    }

    @Test void newProfileEnablesWarningsAndExplicitOffSurvivesReload() {
        assertTrue(styles.get().turboWarning());
        assertFalse(styles.get().permanentTurboDismiss());
        styles.change(styles.get().toggleTurboWarning());
        styles.sync();
        styles = new StylePreferences(directory);
        styles.sync();
        assertFalse(styles.get().turboWarning());
        miningPress++;
        poll(List.of(bar(90).append("100%")), 100);
        assertEquals("", charge.percentage());
    }

    @Test void idleHudCannotOpenWarningUntilAQuickMiningClick() {
        var full = bar(90).append("100%");
        poll(List.of(full), 0);
        assertEquals("", charge.percentage());
        miningPress++;
        poll(List.of(full), 50);
        assertEquals("100%", charge.percentage());
        assertEquals(1, charge.strength(300));
        poll(List.of(), 350);
        poll(List.of(), 1350);
        poll(List.of(full), 1400);
        assertEquals("", charge.percentage());
        assertEquals(0, charge.strength(1700));
    }

    @Test void quickMiningPressCanRecoverAChargeBarThatArrivesOnTheNextTick() {
        var full = bar(90).append("100%");
        miningPress++;
        poll(List.of(), 50);
        poll(List.of(full), 100);
        assertEquals("100%", charge.percentage());
        charge.leaveGameplay(miningPress);
        poll(List.of(full), 150);
        assertEquals("", charge.percentage());
        miningPress++;
        poll(List.of(), 200);
        poll(List.of(full), 1200);
        assertEquals("", charge.percentage());
    }

    @Test void briefHudGapKeepsEntranceAndCachedBarRearmsExpiry() {
        var full = bar(90).append("100%");
        miningPress++;
        poll(List.of(full), 0);
        poll(List.of(), 80);
        poll(List.of(full), 160);
        assertEquals(1, charge.strength(240));
        poll(List.of(), 900);
        poll(List.of(), 1200);
        assertEquals("100%", charge.percentage());
        poll(List.of(bar(88).append("97.9%")), 1250);
        assertEquals("", charge.percentage());
    }

    @Test void changingThresholdRechecksCachedBarOnlyDuringGameplay() {
        var bar = bar(72).append("80%");
        poll(List.of(bar), 0);
        styles.change(styles.get().withTurboThreshold(80));
        poll(List.of(bar), 100);
        assertEquals("", charge.percentage());
        miningBlock = true;
        poll(List.of(bar), 200);
        assertEquals("80%", charge.percentage());
        styles.change(styles.get().withTurboThreshold(100));
        poll(List.of(bar), 300);
        assertEquals("", charge.percentage());
        poll(List.of(bar(90).append("100%")), 400);
        assertEquals(1, charge.strength(640));
        charge.shown();
        assertTrue(charge.dismiss(styles, miningPress, false));
        styles.change(styles.get().withTurboThreshold(1));
        poll(List.of(bar), 700);
        assertEquals("", charge.percentage());
        miningPress++;
        poll(List.of(bar), 800);
        assertEquals("80%", charge.percentage());
    }

    @Test void leavingGameplayClearsRenderedWarningAndSnapshotsPendingPress() {
        var full = bar(90).append("100%");
        miningPress++;
        poll(List.of(full), 0);
        charge.shown();
        charge.leaveGameplay(++miningPress);
        assertFalse(charge.dismiss(styles, miningPress, false));
        poll(List.of(full), 100);
        assertEquals("", charge.percentage());
        charge = new TurboCharge(miningPress);
        poll(List.of(full), 200);
        assertEquals("", charge.percentage());
    }

    @Test void temporaryDismissalSurvivesHudChangesUntilAnotherMiningPress() {
        var full = bar(89).append("99.4%");
        miningPress = 1;
        miningBlock = true;
        assertFalse(charge.dismiss(styles, miningPress, false));
        poll(List.of(full), 0);
        assertFalse(charge.dismiss(styles, miningPress, false), "only consume a click on a rendered warning");
        charge.shown();
        assertTrue(charge.dismiss(styles, miningPress, false));
        assertFalse(charge.dismiss(styles, miningPress, false), "the next click belongs to Minecraft");
        assertEquals("", charge.percentage());
        poll(List.of(), 250);
        poll(List.of(bar(0)), 300);
        poll(List.of(bar(88).append("97.9%")), 350);
        poll(List.of(full), 400);
        assertEquals(0, charge.strength(700));
        assertEquals("", charge.percentage());

        // A held attack keeps its press number across blocks. The next mining press
        // can bring back the exact same cached boss bar, with no server update.
        miningPress++;
        poll(List.of(full), 800);
        assertEquals("99.4%", charge.percentage());
        assertTrue(charge.strength(1100) > 0);
    }

    @Test void reconnectAndReloadKeepSnoozeAndRespectTheNormalChargeThreshold() {
        var full = bar(90).append("100%");
        miningPress++;
        poll(List.of(full), 0);
        charge.shown();
        assertTrue(charge.dismiss(styles, miningPress, false));
        styles.sync();
        styles = new StylePreferences(directory);
        charge = new TurboCharge(miningPress);
        poll(List.of(full), 100);
        assertEquals("", charge.percentage(), "wait for saved preferences");
        styles.sync();
        poll(List.of(full), 200);
        assertEquals("", charge.percentage());
        miningPress++;
        miningBlock = true;
        poll(List.of(bar(70).append("80%")), 300);
        assertEquals("", charge.percentage());
        poll(List.of(full), 400);
        assertEquals("100%", charge.percentage());
    }

    @Test void permanentDismissalSurvivesMiningAndRestartUntilManuallyEnabled() {
        styles.change(styles.get().toggleTurboDismiss());
        var full = bar(90).append("100%");
        miningPress++;
        poll(List.of(full), 0);
        charge.shown();
        assertFalse(charge.dismiss(styles, miningPress, false));
        assertTrue(styles.get().turboWarning());
        styles.sync();
        styles = new StylePreferences(directory);
        styles.sync();
        assertTrue(styles.get().turboWarning());
        assertTrue(styles.get().permanentTurboDismiss());
        assertTrue(charge.dismiss(styles, miningPress, true));
        assertFalse(styles.get().turboWarning());
        styles.sync();
        styles = new StylePreferences(directory);
        styles.sync();
        charge = new TurboCharge(miningPress);
        miningPress++;
        poll(List.of(full), 200);
        assertEquals("", charge.percentage());
        charge.shown();
        assertFalse(charge.dismiss(styles, miningPress, false));
        styles.change(styles.get().toggleTurboWarning());
        poll(List.of(full), 300);
        assertEquals("", charge.percentage());
        miningPress++;
        poll(List.of(full), 350);
        assertEquals("100%", charge.percentage());
    }

    private static net.minecraft.network.chat.MutableComponent bar(int position) {
        var font = new FontDescription.Resource(Identifier.fromNamespaceAndPath("minebounds", "hud_glyphs_4"));
        return Component.literal(" ").append(Component.literal(String.valueOf((char) (0xeb34 + position)))
                .withStyle(style -> style.withFont(font)));
    }

    @Test void followsAnUpdatedBossBarWithTheSameComponentIdentity() {
        miningBlock = true;
        var full = bar(90).append("100%");
        poll(List.of(full), 0);
        assertEquals("100%", charge.percentage());
        full.getSiblings().set(1, Component.literal("10%"));
        poll(List.of(full), 100);
        assertEquals("", charge.percentage());
    }

    @Test
    void holdsWarningAndRearmsAfterDrain() {
        miningBlock = true;
        poll(List.of(bar(88).append("97.9%")), 0);
        assertEquals("", charge.percentage());
        poll(List.of(bar(88).append("98.0%")), 100);
        assertEquals("98.0%", charge.percentage());
        assertEquals(0, charge.strength(100));
        poll(List.of(bar(89).append("99.4%")), 700);
        assertTrue(charge.strength(700) > .8f);
        poll(List.of(bar(89).append("99.4%")), 1300);
        assertEquals(charge.strength(700), charge.strength(1300));
        poll(List.of(bar(0)), 1400);
        poll(List.of(bar(90).append("100%")), 1500);
        assertEquals(0, charge.strength(1500));
        assertEquals(1, charge.strength(1740));
    }

    @Test
    void ignoresOtherHudValuesAndExpiresMissingHud() {
        miningBlock = true;
        poll(List.of(Component.literal("99.9% \ueb8e"), bar(91)), 10);
        assertEquals(0, charge.strength(10));
        poll(List.of(bar(89).append("99.4%")), 20);
        poll(List.of(), 30);
        assertTrue(charge.strength(300) > 0);
        poll(List.of(), 1030);
        assertEquals(0, charge.strength(1030));
        poll(List.of(bar(89).append("99.4%")), 1040);
        charge.leaveGameplay(miningPress);
        assertEquals(0, charge.strength(1400));
    }

    @Test
    void readsAdjacentTurboPercentageAcrossSpacerSpans() {
        miningBlock = true;
        Component sample = bar(72).append("\uf021").append("80.2%").append("\uf0b5").append("99.9%");
        poll(List.of(sample), 0);
        assertEquals(0, charge.strength(500));
        poll(List.of(bar(88).append("\uf021").append("98.0%")), 500);
        assertEquals(.65f, charge.strength(740));
        assertEquals("98.0%", charge.percentage());
        poll(List.of(bar(89).append("\uf021").append("99.5%")), 750);
        assertTrue(charge.strength(750) > .9f);
        assertEquals("99.5%", charge.percentage());
        poll(List.of(bar(91)), 800);
        assertTrue(charge.strength(800) > 0);
        poll(List.of(bar(91)), 1800);
        assertEquals(0, charge.strength(1800));
        assertEquals("", charge.percentage());
    }
}
