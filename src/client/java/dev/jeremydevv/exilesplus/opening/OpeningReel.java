package dev.jeremydevv.exilesplus.opening;

import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

public final class OpeningReel {
    public record Card(ItemStack stack, String rarity) {
        public Card {
            stack = stack.copy();
            rarity = rarity == null ? "" : rarity;
        }
    }

    private List<Card> rewards = List.of(), previews = List.of();
    private List<Card> featured = List.of();
    private String source;
    private long started;
    private boolean summary;
    private final int[] lastTick = new int[2];
    private int rows = 4;
    private boolean firstLock;
    private boolean entered, tension, celebrated;

    public void start(String source, List<Card> rewards, List<Card> previews, boolean reducedMotion) {
        dismiss();
        this.source = source;
        this.rewards = List.copyOf(rewards);
        this.previews = List.copyOf(previews);
        featured = this.rewards.stream().sorted(java.util.Comparator.comparingInt((Card card) -> tier(card.rarity())).reversed())
                .limit(OpeningMotion.lanes(this.rewards.size())).toList();
        summary = reducedMotion || previews.isEmpty();
        started = System.nanoTime();
        java.util.Arrays.fill(lastTick, 0);
        firstLock = false;
        entered = false;
        tension = false;
        celebrated = false;
    }

    private long elapsed() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    public boolean active() {
        return active(elapsed());
    }

    private boolean active(long time) {
        if (rewards.isEmpty()) return false;
        if (OpeningMotion.at(time, rewards.size(), rows, summary).finished()) dismiss();
        return !rewards.isEmpty();
    }

    public void skip() {
        long time = elapsed();
        if (!active(time)) return;
        if (OpeningMotion.at(time, rewards.size(), rows, summary).summary()) {
            dismiss();
        } else {
            summary = true;
            started = System.nanoTime();
        }
    }

    public void dismiss() {
        featured = List.of();
        rewards = List.of();
        previews = List.of();
    }

    public void render(GuiGraphicsExtractor g, int width, int height) {
        rows = Math.max(1, (height - 44) / 28);
        long time = elapsed();
        if (!active(time)) return;
        var frame = OpeningMotion.at(time, rewards.size(), rows, summary);
        int count = frame.count();
        int first = Math.max(0, frame.first());
        int center = width / 2;
        int lanes = featured.size();
        int cardHeight = lanes == 1 ? Math.clamp(height / 4, 36, 74) : Math.clamp((height - 101) / 3, 22, 58);
        int labelSpace = lanes == 1 ? 46 : 30;
        int bandHeight = frame.summary() ? 37 + count * 28 : 40 + lanes * (cardHeight + labelSpace);
        int top = (height - bandHeight) / 2, bottom = top + bandHeight;
        int color = frame.landed() ? rarityColor(featured.getFirst().rarity()) : GOLD;
        Font font = Minecraft.getInstance().font;
        g.nextStratum();
        g.fillGradient(0, top - 14, width, top, 0x00101517, 0xb5101517);
        g.fillGradient(0, top, width, bottom, 0xfa192025, 0xfb101419);
        g.fillGradient(0, bottom, width, bottom + 14, 0xb5101517, 0x00101517);
        g.fill(0, top, width, top + 1, tint(color, 125));
        g.fill(0, bottom - 1, width, bottom, tint(color, 80));
        var lastLane = lanes == 1 || frame.summary() ? frame : OpeningMotion.spin(time, 1);
        sounds(frame, lastLane);
        String position = rewards.size() == 1 ? "" : "  ·  " + rewards.size() + " rewards";
        if (frame.summary() && rewards.size() > rows) position = "  ·  " + (first + 1)
                + (count > 1 ? "–" + (first + count) : "") + " / " + rewards.size();
        String title = fit(font, source, width - 16 - font.width(position)) + position;
        centered(g, font, title, center, top + 7, width - 16, MUTED);
        if (frame.summary()) {
            int inset = Math.max(8, (width - 390) / 2);
            for (int i = 0; i < count; i++) {
                Card card = rewards.get(first + i);
                int y = top + 20 + i * 28;
                g.fill(inset, y, width - inset, y + 26, cardBackground(card.rarity()));
                g.fill(inset, y, inset + 2, y + 26, rarityColor(card.rarity()));
                g.item(card.stack(), inset + 8, y + 5);
                label(g, font, card, inset + 34, y + 4, width - inset - 8);
            }
            centered(g, font, "Esc to dismiss", center, bottom - 12, width - 16, MUTED);
            return;
        }

        for (int lane = 0; lane < lanes; lane++) {
            int y = top + 23 + lane * (cardHeight + labelSpace);
            drawLane(g, font, width, y, cardHeight, lane, lane == 0 ? frame : lastLane, time);
        }
        centered(g, font, "Esc to skip", center, bottom - 12, width - 16, MUTED);
    }

    private void drawLane(GuiGraphicsExtractor g, Font font, int width, int y, int cardHeight,
                          int lane, OpeningMotion.Frame frame, long time) {
        int center = width / 2;
        int pitch = OpeningMotion.cardPitch(width);
        int radius = OpeningMotion.visibleRadius(width, pitch);
        int halfCard = (pitch - 1) / 2;
        var winner = featured.get(lane);
        int color = rarityColor(winner.rarity());
        double distance = frame.distance();
        int nearest = (int) Math.round(-distance);
        g.fill(0, y - 2, width, y + cardHeight + 2, 0xff090d10);
        g.enableScissor(0, y, width, y + cardHeight);
        for (int offset = nearest - radius; offset <= nearest + radius; offset++) {
            int x = center + (int) Math.round((offset + distance) * pitch);
            if (x + halfCard < 0 || x - halfCard >= width) continue;
            Card card = offset == 0 ? winner : previews.get(Math.floorMod(offset + 13 * lane, previews.size()));
            int accent = rarityColor(card.rarity());
            g.fillGradient(x - halfCard, y, x + halfCard, y + cardHeight, 0xff20292f, cardBackground(card.rarity()));
            g.fillGradient(x - halfCard, y + cardHeight * 2 / 3, x + halfCard, y + cardHeight,
                    tint(accent, 0), tint(accent, 38));
            g.fill(x - halfCard, y + cardHeight - 3, x + halfCard, y + cardHeight, accent);
            if (!frame.landed() || offset != 0) icon(g, card, x, y + cardHeight / 2, cardHeight / 28f);
        }
        g.disableScissor();
        g.nextStratum();
        Card selected = nearest == 0 ? winner : previews.get(Math.floorMod(nearest + 13 * lane, previews.size()));
        String name = selected.stack().getHoverName().getString();
        if (frame.landed()) {
            double impact = Math.clamp((time - OpeningMotion.stop(lane)) / 450.0, 0, 1);
            double spring = Math.exp(-4 * impact) * Math.sin(impact * 5);
            g.fill(0, y - 2, width, y + cardHeight + 2, 0xab0b1013);
            landing(g, width, center, y, cardHeight, color, tier(selected.rarity()), impact);
            g.fill(center - halfCard - 2, y - 3, center + halfCard + 2, y + cardHeight + 3, color);
            g.fillGradient(center - halfCard, y - 1, center + halfCard, y + cardHeight + 1,
                    cardBackground(selected.rarity()), 0xff10181c);
            g.nextStratum();
            icon(g, selected, center, y + cardHeight / 2, (float) (cardHeight / 18.5 * (1 + 0.22 * spring)));
            String amount = " " + quantity(selected);
            float textScale = featured.size() == 2 ? 1.08f : width >= 460 ? 1.5f : 1.18f;
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate(center, y + cardHeight + 6).scale(textScale);
                centered(g, font, name + amount, 0, 0, (int) ((width - 14) / textScale), WHITE);
            } finally {
                pose.popMatrix();
            }
            centered(g, font, selected.rarity(), center, y + cardHeight + (featured.size() == 2 ? 17 : 21), width - 12, color);
        } else {
            for (int i = 0; i < 6; i++) {
                g.fill(center - i, y - i - 1, center + i + 1, y - i, GOLD);
                g.fill(center - i, y + cardHeight + i, center + i + 1, y + cardHeight + i + 1, GOLD);
            }
            centered(g, font, name, center, y + cardHeight + 8, width - 16, MUTED);
        }
    }

    private static void icon(GuiGraphicsExtractor g, Card card, int center, int y, float scale) {
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(center, y).scale(scale);
            g.item(card.stack(), -8, -8);
        } finally {
            pose.popMatrix();
        }
    }

    // A single outward sweep follows the physical stop. Summary mode bypasses it.
    private static void landing(GuiGraphicsExtractor g, int width, int center, int y, int height,
                                int color, int tier, double progress) {
        int run = (int) Math.ceil((1 - Math.pow(1 - progress, 3)) * (width + 1) / 2);
        int alpha = (int) ((1 - progress) * 145);
        g.fill(center - run, y + height / 2, center + run + 1, y + height / 2 + 1, tint(color, alpha));
        if (progress >= 1) return;
        for (int i = 0; i < 3 + tier; i++) {
            double spread = (0.28 + i * 0.075) * run;
            int x = (int) Math.round(spread);
            int rise = (int) Math.round(Math.sin((i + 1) * 2.4) * height * 0.38 * progress);
            int py = y + height / 2 + rise;
            int length = 2 + i % 3;
            g.fill(center + x, py, center + x + length, py + 2, tint(color, alpha + 30));
            g.fill(center - x - length, py, center - x, py + 2, tint(color, alpha + 30));
        }
    }

    private static int tint(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0xffffff);
    }

    private void sounds(OpeningMotion.Frame frame, OpeningMotion.Frame lastLane) {
        var manager = Minecraft.getInstance().getSoundManager();
        if (!entered && !frame.summary()) {
            manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.CHEST_OPEN), 0.88f, 0.52f));
        }
        entered = true;
        // One audible ratchet keeps the two rails legible. After the first lock it follows the second.
        int lane = featured.size() == 2 && frame.landed() ? 1 : 0;
        var ticking = lane == 0 ? frame : lastLane;
        if (!frame.summary() && lastTick[lane] != ticking.crossed()) {
            float brake = Math.min(1, ticking.crossed() / (float) OpeningMotion.TRAVEL);
            manager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.55f - 0.55f * brake, 0.27f + 0.10f * brake));
        }
        lastTick[0] = frame.crossed();
        lastTick[1] = lastLane.crossed();
        if (!tension && !frame.landed() && frame.distance() <= 1.5) {
            manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.VAULT_OPEN_SHUTTER), 1.15f, 0.30f));
            tension = true;
        }
        if (!firstLock && featured.size() == 2 && frame.landed() && !frame.summary() && !lastLane.landed()) {
            manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.VAULT_EJECT_ITEM), 1.12f, 0.33f));
            firstLock = true;
        }
        if (lastLane.landed() && !celebrated) {
            int rank = tier(featured.getFirst().rarity());
            manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP), 1.0f + rank * 0.07f, 0.54f));
            if (!frame.summary()) {
                manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.VAULT_EJECT_ITEM), 0.82f, 0.46f));
                if (rank >= 3) manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME), 1.15f, 0.42f));
                if (rank >= 4) manager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.FIREWORK_ROCKET_TWINKLE), 1.12f, 0.34f));
            }
            celebrated = true;
        }
    }

    private static int tier(String rarity) {
        return switch (rarity.toLowerCase(java.util.Locale.ROOT)) {
            case "common" -> 1;
            case "uncommon" -> 2;
            case "rare" -> 3;
            case "ultra rare" -> 4;
            case "hyper rare" -> 5;
            default -> 0;
        };
    }

    private static int cardBackground(String rarity) {
        return switch (rarity.toLowerCase(java.util.Locale.ROOT)) {
            case "common" -> 0xff443d35;
            case "uncommon" -> 0xff253b2b;
            case "rare" -> 0xff22384b;
            case "ultra rare" -> 0xff49283d;
            case "hyper rare" -> 0xff121920;
            default -> 0xff252d2d;
        };
    }

    private static int rarityColor(String rarity) {
        return switch (rarity.toLowerCase(java.util.Locale.ROOT)) {
            case "uncommon" -> MINT;
            case "rare" -> BLUE;
            case "common" -> 0xffbbaa95;
            case "ultra rare" -> 0xffff9ed0;
            case "hyper rare" -> 0xffc8f0ff;
            default -> SILVER;
        };
    }

    private static String quantity(Card card) {
        return String.format(java.util.Locale.ROOT, "×%,d", card.stack().getCount());
    }

    private static void label(GuiGraphicsExtractor g, Font font, Card card, int left, int y, int right) {
        String amount = quantity(card);
        int available = right - left - font.width(amount) - 6;
        String name = fit(font, card.stack().getHoverName().getString(), available);
        g.text(font, name, left, y, WHITE, false);
        g.text(font, amount, right - font.width(amount), y, GOLD, false);
        if (!card.rarity().isEmpty()) {
            g.text(font, fit(font, card.rarity(), right - left), left, y + 10, rarityColor(card.rarity()), false);
        }
    }

    private static void centered(GuiGraphicsExtractor g, Font font, String value, int x, int y, int width, int color) {
        String text = fit(font, value, width);
        g.text(font, text, x - font.width(text) / 2, y, color, false);
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }
}
