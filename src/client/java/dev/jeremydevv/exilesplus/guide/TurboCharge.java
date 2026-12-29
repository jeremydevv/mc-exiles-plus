package dev.jeremydevv.exilesplus.guide;

import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Reads the MineBounds HUD's Turbo fill glyph, independently of the player's upgrades. */
public final class TurboCharge {
    private static final Identifier HUD = Identifier.fromNamespaceAndPath("minebounds", "hud_glyphs_4");
    // regular.png uses 91 positions, from empty to full in two-pixel steps.
    private static final int EMPTY = 0xeb34;
    private static final int FULL = 0xeb8e;
    private static final Pattern PERCENT = Pattern.compile("^([0-9]{1,3}(?:\\.[0-9]{1,2})?)%");
    private static final long ENTRANCE_MS = 240;

    private static final long HUD_GAP_MS = 1_000;

    private Component source;
    private long missingSince = -1;
    private long miningSignalUntil = -1;
    private int threshold;
    private String percentage = "";
    private float intensity;
    private long started = -1;
    private boolean shown;
    private long lastMiningPress;

    TurboCharge(long miningPress) { lastMiningPress = miningPress; }

    void poll(Iterable<? extends Component> messages, long nowMs, StylePreferences styles, long miningPress,
              boolean miningBlock) {
        if (!styles.loaded()) return;
        var style = styles.get();
        boolean newMiningPress = miningPress != lastMiningPress;
        if (newMiningPress) {
            lastMiningPress = miningPress;
            if (style.turboSnoozed()) {
                style = style.withTurboSnoozed(false);
                styles.change(style);
            }
        }
        // A boss bar can be replayed on login, after menus, or after a temporary HUD gap.
        // Only gameplay can open the warning. Once open, keep it available to dismiss.
        if (!style.showsTurbo()) miningSignalUntil = -1;
        else if (newMiningPress || miningBlock) miningSignalUntil = nowMs + HUD_GAP_MS;
        if (!style.showsTurbo() || (started < 0 && nowMs >= miningSignalUntil)) {
            reset();
            return;
        }
        // Re-evaluate a cached bar when the threshold changes, after the gameplay gate.
        if (threshold != style.turboThreshold()) {
            threshold = style.turboThreshold();
            reset();
        }
        for (Component message : messages) {
            if (message == source) {
                missingSince = -1;
                return;
            }
            Optional<String> signal = chargePercent(message);
            if (signal.isEmpty()) continue;
            source = message;
            missingSince = -1;
            double percent = Double.parseDouble(signal.get());
            if (percent < threshold || percent > 100) {
                clearWarning();
                return;
            }
            if (started < 0) started = nowMs;
            percentage = signal.get() + "%";
            intensity = threshold == 100 ? 1f : (float) (0.65 + 0.35 * (percent - threshold) / (100 - threshold));
            return;
        }
        if (started >= 0) {
            if (missingSince < 0) missingSince = nowMs;
            if (nowMs - missingSince < HUD_GAP_MS) return;
        }
        reset();
    }

    private static Optional<String> chargePercent(Component message) {
        var spans = new StringBuilder();
        message.visitWithoutResult((style, text) -> {
            boolean hud = style.getFont() instanceof FontDescription.Resource font && font.id().equals(HUD);
            for (int i = 0; i < text.length(); i++) {
                char glyph = text.charAt(i);
                if (hud && glyph >= EMPTY && glyph <= FULL) spans.append(glyph);
                else if (glyph < 0xf000 || glyph > 0xf200) spans.append(Character.getType(glyph) == Character.PRIVATE_USE ? '!' : glyph);
            }
            return Optional.empty();
        }, Style.EMPTY);
        for (int i = 0; i < spans.length(); i++) {
            int glyph = spans.charAt(i);
            if (glyph < EMPTY || glyph > FULL) continue;
            var percent = PERCENT.matcher(spans).region(i + 1, spans.length());
            if (percent.find()) return Optional.of(percent.group(1));
            return glyph == EMPTY ? Optional.of("0") : Optional.empty();
        }
        return Optional.empty();
    }

    public float strength(long nowMs) {
        long elapsed = nowMs - started;
        if (started < 0 || elapsed <= 0) return 0;
        return intensity * Math.min(1f, elapsed / (float) ENTRANCE_MS);
    }

    public String percentage() {
        return percentage;
    }

    void shown() { shown = started >= 0; }

    boolean dismiss(StylePreferences styles, long miningPress, boolean shift) {
        var style = styles.get();
        if (!shown || !style.showsTurbo() || (style.permanentTurboDismiss() && !shift)) return false;
        leaveGameplay(miningPress);
        styles.change(style.dismissTurbo());
        return true;
    }

    void leaveGameplay(long miningPress) {
        lastMiningPress = miningPress;
        miningSignalUntil = -1;
        reset();
    }

    private void reset() {
        source = null;
        clearWarning();
    }

    private void clearWarning() {
        missingSince = -1;
        shown = false;
        percentage = "";
        intensity = 0;
        started = -1;
    }
}
