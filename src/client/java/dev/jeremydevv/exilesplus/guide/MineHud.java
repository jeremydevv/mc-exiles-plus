package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.mines.MineLayout.Bounds;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

public final class MineHud {
    static final MineEvent[] EVENTS = MineEvent.values();
    private static final ItemStack[] ICONS = new ItemStack[EVENTS.length];

    private static final MenuLayout.Box[] RESERVED = new MenuLayout.Box[HudPlacement.COUNT];
    private static final Label[] LABELS = new Label[EVENTS.length];

    record Label(String status, boolean compact, int width, long refreshAt, String name, String value,
                         int color, float scale, int valueX) {}

    private static Bounds pendingUpgrades;
    private static String bindingId, bindingLabel;
    private static Language bindingLanguage;

    private MineHud() {}

    private static String detailsKey(Minecraft client) {
        var binding = client.options.keyPlayerList;
        if (binding.isUnbound()) return null;
        String id = binding.saveString();
        var language = Language.getInstance();
        if (!id.equals(bindingId) || language != bindingLanguage) {
            bindingId = id;
            bindingLanguage = language;
            bindingLabel = binding.getTranslatedKeyMessage().getString();
        }
        return bindingLabel;
    }

    private static boolean detailsHeld(Minecraft client, GuideSession session) {
        return session.hudActive(client)
                && client.gui.screen() == null && client.gui.overlay() == null && client.isWindowActive()
                && !client.gui.hud.isHidden() && client.options.keyPlayerList.isDown();
    }

    // The player list draws later than the other HUD widgets. Draw only the expanded panel over it.
    static void renderUpgrades(GuiGraphicsExtractor graphics, GuideSession session) {
        var bounds = pendingUpgrades;
        pendingUpgrades = null;
        if (bounds == null) return;
        var client = Minecraft.getInstance();
        if (detailsHeld(client, session) && session.pickaxe() != null && session.mineLayout().pickaxeVisible())
            PickaxeHud.draw(graphics, session, bounds, false, true, detailsKey(client));
    }

    static MenuLayout.Box[] render(GuiGraphicsExtractor g, GuideSession session, MenuLayout.Box map, int remainingSeconds) {
        pendingUpgrades = null;
        RESERVED[HudPlacement.MAP] = map;
        if (session.mineLayout().enabled()) draw(g, session, null, map != null);
        else java.util.Arrays.fill(RESERVED, 0, EVENTS.length, null);
        drawCounters(g, session, HudPlacement.NONE, false, remainingSeconds > 0);
        drawPickaxe(g, session, false, false, remainingSeconds > 0);
        if (remainingSeconds > 0) drawCombat(g, session, remainingSeconds, false);
        else RESERVED[HudPlacement.COMBAT] = null;
        return RESERVED;
    }

    static void preview(GuiGraphicsExtractor g, GuideSession session, int selected) {
        boolean timer = selected >= 0 && selected < HudPlacement.MAP;
        boolean selectedCounter = selected > HudPlacement.MAP && selected < HudPlacement.COMBAT;
        if (selected != HudPlacement.PICKAXE && selected != HudPlacement.NONE) drawPickaxe(g, session, false, true, true);
        if (timer || selectedCounter) drawCombat(g, session, 10, false);
        if (timer) drawCounters(g, session, selected, true, true);
        draw(g, session, timer ? EVENTS[selected] : null, MinimapHud.settings().visible());
        if (!timer) drawCounters(g, session, selected, true, true);
        if (!timer && !selectedCounter) drawCombat(g, session, 10, selected == HudPlacement.COMBAT);
        if (selected == HudPlacement.PICKAXE || selected == HudPlacement.NONE)
            drawPickaxe(g, session, selected == HudPlacement.PICKAXE, true, true);
    }

    private static void drawPickaxe(GuiGraphicsExtractor g, GuideSession session, boolean selected, boolean preview, boolean combat) {
        int rows = PickaxeHud.rows(session, preview);
        if (rows == 0) {
            RESERVED[HudPlacement.PICKAXE] = null;
            return;
        }
        int width = g.guiWidth(), height = g.guiHeight();
        var map = (preview || session.active()) && MinimapHud.settings().visible() ? MinimapHud.bounds(width, height) : null;
        var client = Minecraft.getInstance();
        var pickaxe = session.pickaxe();
        boolean hasEnchants = pickaxe != null && !pickaxe.enchantments().isEmpty();
        boolean showDetails = hasEnchants && !preview && detailsHeld(client, session);
        var b = HudPlacement.bounds(HudPlacement.PICKAXE, session.mineLayout(), width, height, map,
                counterRows(session, CounterKind.MAP, preview), counterRows(session, CounterKind.CONTRACT, preview),
                rows, combat, showDetails);
        reserve(HudPlacement.PICKAXE, b);
        if (showDetails) pendingUpgrades = b;
        else PickaxeHud.draw(g, session, b, selected, false, hasEnchants ? detailsKey(client) : null);
    }

    private static int counterRows(GuideSession session, CounterKind kind, boolean preview) {
        return CounterHud.rows(session, kind, preview);
    }

    private static void drawCombat(GuiGraphicsExtractor g, GuideSession session, int seconds, boolean selected) {
        var b = session.mineLayout().combatBounds(g.guiWidth(), g.guiHeight());
        reserve(HudPlacement.COMBAT, b);
        var box = RESERVED[HudPlacement.COMBAT];
        var art = new MenuArt.Native(Minecraft.getInstance().font, g);
        art.rect(box, selected ? GOLD : CORAL);
        art.fill(box.x() + 1, box.y() + 1, box.right() - 1, box.bottom() - 1, 0xef301c1c);
        art.text("Combat", box.x() + 6, box.cy(), WHITE);
        art.right(seconds + "s", box.right() - 6, box.cy(), CORAL);
    }

    private static void drawCounters(GuiGraphicsExtractor g, GuideSession session, int selected, boolean preview, boolean combat) {
        var layout = session.mineLayout();
        int w = g.guiWidth(), h = g.guiHeight();
        var map = (preview || session.active()) && MinimapHud.settings().visible() ? MinimapHud.bounds(w, h) : null;
        int mapRows = counterRows(session, CounterKind.MAP, preview);
        int contractRows = counterRows(session, CounterKind.CONTRACT, preview);
        int pickaxeRows = PickaxeHud.rows(session, preview);
        var art = new MenuArt.Native(Minecraft.getInstance().font, g);
        // Paint the selection last, even when two saved positions overlap.
        for (int i = 0; i < HudPlacement.COUNTERS.length; i++) {
            int index = selected == HudPlacement.id(CounterKind.MAP) ? HudPlacement.COUNTERS.length - 1 - i : i;
            var kind = HudPlacement.COUNTERS[index];
            int id = HudPlacement.id(kind);
            var lines = session.counters().lines(kind);
            if (!layout.visible(kind) || (!preview && lines.isEmpty())) {
                RESERVED[id] = null;
                continue;
            }
            var b = HudPlacement.bounds(id, layout, w, h, map, mapRows, contractRows, pickaxeRows, combat);
            reserve(id, b);
            CounterHud.draw(g, art, kind, b, lines, id == selected);
        }
    }

    private static void draw(GuiGraphicsExtractor g, GuideSession session, MineEvent selected, boolean mapVisible) {
        long now = System.currentTimeMillis();
        var art = new MenuArt.Native(Minecraft.getInstance().font, g);
        var layout = session.mineLayout();
        var map = mapVisible ? MinimapHud.bounds(g.guiWidth(), g.guiHeight()) : null;
        for (var event : EVENTS) {
            if (event != selected && layout.visible(event)) drawWidget(g, art, session, event, now, false, map);
            else RESERVED[event.ordinal()] = null;
        }
        if (selected != null) drawWidget(g, art, session, selected, now, true, map);
    }

    private static void drawWidget(GuiGraphicsExtractor g, MenuArt art, GuideSession session,
                                   MineEvent event, long now, boolean selected, MenuLayout.Box map) {
        var layout = session.mineLayout();
        var b = HudPlacement.timerBounds(layout, event, g.guiWidth(), g.guiHeight(), map);
        int x = b.x(), y = b.y(), end = x + b.width(), bottom = y + b.height();
        reserve(event.ordinal(), b);
        boolean compact = layout.compact(event);
        String status = session.mineTimers().status(event, now);
        if (selected && !layout.visible(event)) status = "Hidden";
        if (status.isBlank()) status = waiting(event);
        var label = label(art, event, status, compact, b.width(), now);
        if (selected) g.fill(x, y, end, bottom, GOLD);
        int border = selected ? 1 : 0;
        g.fill(x + border, y + border, end - border, bottom - border, 0xef192020);
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x + 3, y + (compact ? 2 : 4));
            if (compact) pose.scale(.625f);
            var icon = icon(event);
            if (icon != null) g.item(icon, 0, 0);
            else MenuIcon.CLOCK.draw(art, 8, 8, 1, SILVER);
        } finally {
            pose.popMatrix();
        }
        int left = x + (compact ? 16 : 23);
        if (!compact) art.text(label.name, left, y + 7, WHITE);
        pose.pushMatrix();
        try {
            pose.translate(left, y + (compact ? 7 : 17)).scale(label.scale);
            if (compact) art.text(label.name, 0, 0, WHITE);
            art.text(label.value, label.valueX, 0, label.color);
        } finally {
            pose.popMatrix();
        }
    }

    private static void reserve(int id, Bounds b) {
        var old = RESERVED[id];
        if (old == null || old.x() != b.x() || old.y() != b.y() || old.w() != b.width() || old.h() != b.height())
            RESERVED[id] = new MenuLayout.Box(b.x(), b.y(), b.width(), b.height());
    }

    // Status text changes once a second. Remeasure periodically so font/resource-pack changes apply too.
    static Label label(MenuArt art, MineEvent event, String status, boolean compact, int width, long now) {
        var old = LABELS[event.ordinal()];
        if (old != null && old.compact == compact && old.width == width && old.status.equals(status)
                && now < old.refreshAt && now >= old.refreshAt - 1000) return old;
        int room = Math.max(1, width - (compact ? 20 : 26));
        String name = compact ? shortName(event) : art.fit(event.title(), room);
        String value = compact ? status.replace("Closes in ", "End ")
                .replace("Closes within ", "End ≤").replace("May close in ", "End ")
                .replace("Rotation in ", "Turn ").replace("Echo ", "#").replace(" · ", " ") : status;
        int valueWidth = art.width(value);
        int span = valueWidth + (compact ? art.width(name) + 6 : 0);
        float scale = Math.min(1f, (float) room / Math.max(1, span));
        int valueX = compact ? Math.round(room / scale) - valueWidth : 0;
        int color = status.startsWith("Closes") ? MINT : status.startsWith("Opens") ? GOLD
                : status.startsWith("May close") ? CORAL
                : status.contains(" · ") || status.startsWith("Rotation") ? BLUE : MUTED;
        var label = new Label(status, compact, width, now + 1000, name, value, color, scale, valueX);
        LABELS[event.ordinal()] = label;
        return label;
    }

    static String waiting(MineEvent event) {
        return switch (event) {
            case MILLENNIUM -> "Check Wardenfall sign";
            case ECHO -> "Awaiting Echo shift";
            case SHIMMER -> "Check color board";
            case DELVE, ENIGMA -> "Refill at 70% mined";
            case MUTATION -> "Always open";
            default -> "Awaiting schedule";
        };
    }

    private static String shortName(MineEvent event) {
        return switch (event) {
            case LAKESIDE -> "Lake";
            case OCEANIC -> "Ocean";
            case ANUBIS -> "Anubis";
            case MAGMA -> "Magma";
            case WARDEN -> "Warden";
            case DEPTHS -> "Depths";
            case MILLENNIUM -> "Millen.";
            case DEADLANDS -> "Pits";
            case ECHO -> "Echo";
            case SHIMMER -> "Shimmer";
            case DELVE -> "Delve";
            case MUTATION -> "Mut.";
            case ENIGMA -> "Enigma";
        };
    }

    static ItemStack icon(MineEvent event) {
        if (!hasWorld()) return null;
        int i = event.ordinal();
        if (ICONS[i] == null) {
            ICONS[i] = new ItemStack(switch (event) {
                case LAKESIDE -> Items.LILY_PAD;
                case OCEANIC -> Items.TRIDENT;
                case ANUBIS -> Items.GOLDEN_HELMET;
                case MAGMA -> Items.MAGMA_CREAM;
                case WARDEN -> Items.SCULK_CATALYST;
                case DEPTHS -> Items.DEEPSLATE;
                case MILLENNIUM -> Items.CLOCK;
                case DEADLANDS -> Items.BONE;
                case ECHO -> Items.ECHO_SHARD;
                case SHIMMER -> Items.AMETHYST_SHARD;
                case DELVE -> Items.DIAMOND_PICKAXE;
                case MUTATION -> Items.FERMENTED_SPIDER_EYE;
                case ENIGMA -> Items.ENDER_EYE;
            });
        }
        return ICONS[i];
    }
}
