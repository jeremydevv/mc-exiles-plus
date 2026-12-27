package dev.jeremydevv.exilesplus.guide;

import java.util.Arrays;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Original 7-pixel symbols keyed by the map's public icon names. Adjacent pixels share a quad. */
public enum PoiIcon {
    HOSTILE(0xffff8978, 0x41, 0x63, 0x36, 0x1c, 0x36, 0x22, 0x55),
    SAFE(0xff83e6ac, 0x1c, 0x7f, 0x41, 0x41, 0x22, 0x14, 0x08),
    FLIGHT(0xff8edfff, 0x7f, 0x7e, 0x60, 0x7c, 0x78, 0x60, 0x40),
    SPECIAL(0xffd7a3ff, 0x08, 0x1c, 0x36, 0x63, 0x36, 0x1c, 0x08),
    BOSS(0xffff7059, 0x41, 0x49, 0x6b, 0x7f, 0x55, 0x7f, 0x22),
    PORTAL(0xffc396ff, 0x3e, 0x63, 0x49, 0x55, 0x49, 0x63, 0x3e),
    SPAWN(0xffffd278, 0x08, 0x1c, 0x3e, 0x7f, 0x22, 0x2a, 0x2a),
    NPC(0xffffd687, 0x1c, 0x3e, 0x3e, 0x1c, 0x00, 0x3e, 0x7f),
    BUY(0xff80e4ad, 0x08, 0x08, 0x2a, 0x1c, 0x08, 0x41, 0x7f),
    SELL(0xff88ceff, 0x08, 0x1c, 0x2a, 0x08, 0x08, 0x41, 0x7f),
    UNIQUE(0xffffd477, 0x08, 0x08, 0x3e, 0x7f, 0x3e, 0x08, 0x08),
    MINE(0xff90eced),
    PIN(0xffd8edff, 0x1c, 0x3e, 0x36, 0x3e, 0x1c, 0x08, 0x08);

    final int color;
    private final int[] spans;
    private static final String[] LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".split("");

    PoiIcon(int color, int... rows) {
        this.color = color;
        int[] packed = new int[28];
        int size = 0;
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < 7; x++) {
                if ((rows[y] & (64 >> x)) == 0) continue;
                int start = x;
                while (x < 6 && (rows[y] & (32 >> x)) != 0) x++;
                packed[size++] = y << 8 | start << 4 | (x + 1);
            }
        }
        spans = Arrays.copyOf(packed, size);
    }

    public int tint() { return color; }

    public static PoiIcon forKey(String key) {
        return switch (key) {
            case "camp-hostile" -> HOSTILE;
            case "camp-safe" -> SAFE;
            case "flight" -> FLIGHT;
            case "special-mine" -> SPECIAL;
            case "boss" -> BOSS;
            case "portal" -> PORTAL;
            case "spawn" -> SPAWN;
            case "npc" -> NPC;
            case "npc-buy" -> BUY;
            case "npc-sell" -> SELL;
            case "npc-special" -> UNIQUE;
            default -> key.length() == 1 && key.charAt(0) >= 'a' && key.charAt(0) <= 'z' ? MINE : PIN;
        };
    }

    public void draw(GuiGraphicsExtractor g, Font font, String key, int x, int y) {
        draw(g, font, key, x, y, 255);
    }

    void draw(GuiGraphicsExtractor g, Font font, String key, int x, int y, int alpha) {
        int tint = MarkerSet.fade(color, alpha);
        if (this == MINE) {
            String letter = LETTERS[key.charAt(0) - 'a'];
            g.text(font, letter, x + (8 - font.width(letter)) / 2, y, tint, false);
        } else {
            for (int span : spans) {
                int top = y + (span >> 8);
                g.fill(x + (span >> 4 & 15), top, x + (span & 15), top + 1, tint);
            }
        }
    }
}
