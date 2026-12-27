package dev.jeremydevv.exilesplus.guide;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** One rebindable shortcut. The HUD samples the fill, and only a client tick can open a screen. */
public final class MinimapKey {
    enum Action { NONE, MENU, MAP }
    static final long HOLD_NANOS = 240_000_000L;
    private enum Phase { IDLE, TAP_ONLY, PRESSED, FILLED, BLOCKED }
    private Phase phase = Phase.IDLE;
    private long started;
    private KeyMapping key;

    public static KeyMapping binding() { return KeyMapping.get("key.exiles_plus.pois"); }

    Action tick(Minecraft client, boolean active, boolean changedWorld) {
        if (key == null) key = binding();
        if (key == null) return Action.NONE;
        boolean clicked = false;
        while (key.consumeClick()) clicked = true;
        boolean available = client.player != null && client.gui.screen() == null
                && client.isWindowActive() && !changedWorld;
        return update(clicked, key.isDown(), available, active, active && MinimapHud.settings().visible(), System.nanoTime());
    }

    float progress(Minecraft client) {
        if (phase == Phase.IDLE || phase == Phase.BLOCKED || phase == Phase.TAP_ONLY) return -1;
        if (!client.isWindowActive() || !MinimapHud.settings().visible()) {
            phase = Phase.BLOCKED;
            return -1;
        }
        return key.isDown() ? progress(System.nanoTime()) : -1;
    }

    Action update(boolean clicked, boolean down, boolean available, boolean canExpand, long now) {
        return update(clicked, down, available, canExpand, canExpand, now);
    }

    Action update(boolean clicked, boolean down, boolean available, boolean active, boolean canExpand, long now) {
        if (!available || phase == Phase.BLOCKED || phase != Phase.IDLE && !active || phase != Phase.IDLE && phase != Phase.TAP_ONLY && !canExpand)
            return finish(down, Action.NONE);
        if (phase == Phase.IDLE) {
            if (!clicked) return Action.NONE;
            if (!active || !down) return finish(down, Action.MENU);
            started = now;
            phase = canExpand ? Phase.PRESSED : Phase.TAP_ONLY;
        }
        if (phase == Phase.TAP_ONLY && now - started >= HOLD_NANOS) return finish(down, Action.NONE);
        if (down) progress(now);
        if (phase == Phase.FILLED) return finish(down, Action.MAP);
        return down ? Action.NONE : finish(false, Action.MENU);
    }

    private Action finish(boolean down, Action action) {
        phase = down ? Phase.BLOCKED : Phase.IDLE;
        return action;
    }

    float progress(long now) {
        if (phase == Phase.PRESSED) {
            long elapsed = now - started;
            if (elapsed < HOLD_NANOS) return Math.clamp((float)elapsed / HOLD_NANOS, 0f, Math.nextDown(1f));
            phase = Phase.FILLED;
        }
        // A release between the final rendered frame and the next tick still opens the map.
        return phase == Phase.FILLED ? 1 : -1;
    }
}
