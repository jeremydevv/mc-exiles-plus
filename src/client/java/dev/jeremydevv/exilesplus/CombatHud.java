package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.mixin.BossHealthOverlayAccess;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

/** Recognize a weapon gesture aimed at an inspected Exiles mob, including scripted combat. */
final class CombatHud {
    private static final int TARGET = 1, MELEE = 2, MAGIC = 4, RANGED = 8;
    private long previousAttack;
    private boolean using;
    private boolean beganUse;
    private int slot = -1;

    void reset(long attack) {
        previousAttack = attack;
        slot = -1;
        beganUse = false;
    }

    boolean attacked(Minecraft client, long attack) {
        int gestures = gestures(client.player.getInventory().getSelectedSlot(), attack, client.options.keyUse.isDown());
        if (gestures == 0 || client.player.getMainHandItem().isEmpty()) return false;
        var overlay = (BossHealthOverlayAccess) client.gui.hud.getBossOverlay();
        int signals = 0;
        for (var bar : overlay.exilesPlus$events().values()) {
            signals |= signals(bar.getName());
            if (engaged(signals, gestures)) return true;
        }
        return false;
    }

    int gestures(int currentSlot, long attack, boolean use) {
        int gestures = 0;
        if (currentSlot != slot) {
            beganUse = false;
        } else {
            if (attack != previousAttack) gestures |= MELEE;
            if (use && !using) {
                beganUse = true;
                gestures |= MAGIC;
            }
            if (!use && using && beganUse) {
                gestures |= RANGED;
                beganUse = false;
            }
        }
        slot = currentSlot;
        previousAttack = attack;
        using = use;
        return gestures;
    }

    static boolean engaged(int signals, int gestures) {
        return (signals & TARGET) != 0 && (signals & gestures) != 0;
    }

    // The pack assigns separate glyphs to each vertical position of the same weapon bar.
    // The Single/Multi glyph belongs to the mob inspection panel, not the player's weapon.
    static int signals(Component message) {
        int[] result = {0};
        message.visitWithoutResult((style, text) -> {
            if (style.getFont() instanceof FontDescription.Resource font && font.id().getNamespace().equals("minebounds")) {
                String path = font.id().getPath();
                for (int i = 0; i < text.length();) {
                    int glyph = text.codePointAt(i);
                    i += Character.charCount(glyph);
                    result[0] |= signal(path, glyph);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return result[0];
    }

    private static int signal(String font, int glyph) {
        if (font.equals("hud_glyphs_8")) return glyph == 0xf06b7 || glyph == 0xf06b8 ? TARGET : 0;
        if (font.equals("hud_glyphs_7")) {
            if (glyph == 0xf0672 || glyph == 0xf0673) return TARGET;
            if (glyph >= 0xf0231 && glyph <= 0xf0457) return RANGED;
            if (glyph >= 0xf0458 && glyph <= 0xf04d2) return MAGIC;
        } else if (!font.equals("hud_glyphs_6")) return 0;
        return (glyph >= 0xefce && glyph <= 0xefff || glyph >= 0xf0000 && glyph <= 0xf0230) ? MELEE : 0;
    }
}
