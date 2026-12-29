package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.mines.MineLayout.Bounds;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeCatalog;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Enchantment;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Snapshot;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance.Upgrade;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class PickaxeHud {
    private static final int MAX_ROWS = 8;
    private static final int PLATE = 0xed192020, HEADER = 0xf0262d2d, WELL = 0xff171d1d;
    private static final int DIVIDER = 0xff48544f, FALLBACK_EDGE = 0xff52605a;
    private static final String[] MUTATIONS = {"", "Mut. 1", "Mut. 2", "Mut. 3", "Mut. 4", "Mut. 5"};
    private static final String[] LEVELS = new String[101];
    private static final String[] BONUSES = new String[1000];
    private static final int SHARD = 0xff91dafa;
    private static final Price[] PRICES = new Price[MAX_ROWS];
    private static ItemStack previewIcon;

    private PickaxeHud() { }

    static int rows(GuideSession session, boolean preview) {
        if (!session.mineLayout().pickaxeVisible()) return 0;
        var pickaxe = session.pickaxe();
        return pickaxe == null ? (preview ? 1 : 0) : Math.clamp(pickaxe.enchantments().size(), 1, MAX_ROWS);
    }

    static void draw(GuiGraphicsExtractor g, GuideSession session, Bounds b, boolean selected) {
        draw(g, session, b, selected, false, null);
    }

    static void draw(GuiGraphicsExtractor g, GuideSession session, Bounds b, boolean selected,
                     boolean expanded, String keyLabel) {
        int x = b.x(), y = b.y(), end = x + b.width(), bottom = y + b.height();
        if (b.width() < 32 || b.height() < 28) return;
        var art = new MenuArt.Native(Minecraft.getInstance().font, g);
        var pickaxe = session.pickaxe();
        int count = pickaxe == null ? 0 : pickaxe.enchantments().size();

        art.fill(x, y, end, bottom, selected ? GOLD : DIVIDER);
        art.fill(x + 1, y + 1, end - 1, bottom - 1, PLATE);
        art.fill(x + 1, y + 1, end - 1, y + 26, HEADER);
        art.fill(x + 3, y + 3, x + 25, y + 25, WELL);
        art.fill(x + 3, y + 24, x + 25, y + 25, GOLD);
        var icon = icon(pickaxe);
        if (icon != null) g.fakeItem(icon, x + 6, y + 5);
        else MenuIcon.PICKAXE.draw(art, x + 14, y + 13, 1, SILVER);

        String title = pickaxe == null ? "Your pickaxe" : pickaxe.name();
        if (b.width() >= 55) art.text(art.fit(title, b.width() - 34), x + 29, y + 8, WHITE);
        String where = pickaxe == null ? "HUD preview" : pickaxe.held() ? "In hand" : "Inventory";
        int hintLeft = end - 6;
        if (count > 0 && expanded) {
            hintLeft = drawBalance(art, g, session.shards().display(),
                    session.shards().refreshing(System.nanoTime()), x + 29, hintLeft, y + 19);
        } else if (count > 0 && keyLabel != null && !keyLabel.isBlank()) {
            hintLeft = holdHint(art, keyLabel, x + 29, hintLeft, y + 19);
        }
        if (art.width(where) <= hintLeft - x - 29) art.text(where, x + 29, y + 19, MUTED);
        art.fill(x + 1, y + 26, end - 1, y + 27, DIVIDER);

        if (count == 0) {
            String empty = pickaxe == null ? "Carry a pickaxe to preview" : "No enchants listed";
            if (b.height() >= 42) art.text(art.fit(empty, b.width() - 12), x + 6, y + 36, SILVER);
            return;
        }
        int pitch = expanded ? 26 : 14;
        for (int i = 0; i < Math.min(count, MAX_ROWS); i++) {
            int top = y + 29 + pitch * i;
            if (top + pitch - 2 > bottom - 1) break;
            var enchant = pickaxe.enchantments().get(i);
            if ((i & 1) == 1) art.fill(x + 2, top - 1, end - 2, top + pitch - 1, ROW);
            if (!PickaxeCatalog.draw(g, enchant.name(), x + 5, top, 12)) {
                art.fill(x + 8, top + 3, x + 14, top + 9, FALLBACK_EDGE);
                art.fill(x + 9, top + 4, x + 13, top + 8, SILVER);
            }
            if (expanded) {
                var quote = session.shards().upgrade(enchant);
                if (PRICES[i] == null || PRICES[i].quote() != quote) PRICES[i] = price(quote, enchant.mutation() > 0);
                drawUpgrade(art, g, enchant, PRICES[i], x, end, top);
            } else drawRow(art, enchant, x, end, top);
        }
    }

    static int drawBalance(MenuArt art, GuiGraphicsExtractor g, String balance, boolean refreshing,
                           int left, int right, int cy) {
        String value = balance != null ? balance : refreshing ? "Checking…" : "Awaiting refresh";
        int amountX = right - art.width(value);
        if (amountX < left) return right;
        int iconX = amountX - 11;
        String label = balance == null || balance.startsWith("Last: ") ? "Shards" : "Current Shards";
        int labelX = iconX - art.width(label) - 4;
        if (labelX >= left) art.text(label, labelX, cy, SILVER);
        else labelX = iconX;
        if (iconX >= left) shard(art, g, iconX, cy - 4);
        else labelX = amountX;
        art.text(value, amountX, cy, balance == null ? MUTED : SHARD);
        return labelX - 6;
    }

    static int holdHint(MenuArt art, String key, int left, int right, int cy) {
        int cap = art.width(key) + 6;
        int hold = art.width("Hold") + 4;
        int upgrades = art.width("Upgrades") + 4;
        if (cap + hold + upgrades > right - left) hold = 0;
        if (cap + upgrades > right - left) upgrades = 0;
        if (cap > right - left) return right;
        if (upgrades > 0) art.right("Upgrades", right, cy, SILVER);
        right -= upgrades;
        int x = right - cap;
        art.fill(x, cy - 6, right, cy + 6, 0xff788888);
        art.fill(x + 1, cy - 5, right - 1, cy + 4, 0xff334147);
        art.text(key, x + 3, cy, GOLD);
        if (hold > 0) art.text("Hold", x - hold, cy, SILVER);
        return x - hold - 6;
    }

    record Price(Upgrade quote, String next, String detail, String total, String multiplier, int color) {}

    static Price price(Upgrade quote, boolean mutated) {
        if (quote.status() == ShardBalance.Status.MAX) return new Price(quote, "Max", "Fully upgraded", "", "", MINT);
        if (quote.cost() <= 0) return new Price(quote, "—", "Price unavailable", "", "", MUTED);
        String next = amount(quote.cost());
        if (quote.affordable() < 0) return new Price(quote, next, "Next upgrade", "", "", MUTED);
        if (quote.maxAffordable() == 0) return new Price(quote, next, "Insufficient", "0 (x0)", "(x0)", CORAL);
        boolean range = quote.affordable() != quote.maxAffordable();
        String count = range ? quote.affordable() + "–" + quote.maxAffordable() : Integer.toString(quote.affordable());
        String multiplier = "(x" + count + ")";
        String total = range ? amount(quote.total()) + "–" + amount(quote.maxTotal()) : amount(quote.total());
        return new Price(quote, next, mutated ? "Quest/level" : "", total + " " + multiplier, multiplier,
                range ? GOLD : MINT);
    }

    private static String amount(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    static void drawUpgrade(MenuArt art, GuiGraphicsExtractor g, Enchantment enchant, Price price,
                            int x, int end, int top) {
        int right = end - 6;
        int nextX = right - art.width(price.next());
        int priceLeft = nextX - (price.quote().cost() > 0 ? 11 : 0);
        if (priceLeft < x + 22) return;
        if (price.quote().cost() > 0) shard(art, g, priceLeft, top + 2);
        art.text(price.next(), nextX, top + 6, price.quote().cost() > 0 ? SHARD : price.color());
        drawRow(art, enchant, x, priceLeft - 3, top);

        int detailX = x + 21, detailY = top + 18;
        if (price.total().isEmpty()) {
            if (right - detailX >= 24) art.text(art.fit(price.detail(), right - detailX), detailX, detailY, price.color());
            return;
        }

        // Keep the amount and its multiplier together. Drop optional labels first on small screens.
        int amountX = right - art.width(price.total());
        if (amountX < x + 5) {
            art.right(price.multiplier(), right, detailY, price.color());
            return;
        }
        int iconX = amountX - 11;
        if (iconX >= x + 5) shard(art, g, iconX, detailY - 4);
        art.text(price.total(), amountX, detailY, price.color());
        int labelX = iconX - art.width("Total") - 4;
        int detailWidth = art.width(price.detail());
        if (labelX >= detailX + detailWidth + 5) art.text("Total", labelX, detailY, MUTED);
        if (!price.detail().isEmpty() && detailX + detailWidth + 5 <= iconX)
            art.text(price.detail(), detailX, detailY, price.color());
    }

    private static void shard(MenuArt art, GuiGraphicsExtractor g, int x, int y) {
        if (PickaxeCatalog.drawShard(g, x, y)) return;
        art.fill(x + 4, y, x + 6, y + 2, SHARD);
        art.fill(x + 3, y + 1, x + 7, y + 5, SHARD);
        art.fill(x + 1, y + 3, x + 6, y + 7, SHARD);
        art.fill(x + 2, y + 6, x + 4, y + 8, SHARD);
        art.fill(x + 4, y + 2, x + 5, y + 5, WHITE);
        art.fill(x + 3, y + 4, x + 4, y + 6, WHITE);
        art.fill(x + 5, y + 4, x + 6, y + 7, 0xff478caf);
    }

    static void drawRow(MenuArt art, Enchantment enchant, int x, int end, int top) {
        String level = levelLabel(enchant.level());
        int levelEnd = end - 6;
        int levelWidth = art.width(level);
        if (levelEnd - levelWidth < x + 21) return;
        if (enchant.bonus() > 0) {
            int bonus = enchant.bonus();
            if (BONUSES[bonus] == null) BONUSES[bonus] = "+" + bonus;
            String added = BONUSES[bonus];
            if (levelEnd - levelWidth - art.width(added) - 3 >= x + 21) {
                art.right(added, levelEnd, top + 6, MINT);
                levelEnd -= art.width(added) + 3;
            }
        }
        int nameEnd = levelEnd - levelWidth - 5;
        if (enchant.mutation() > 0) {
            String rank = MUTATIONS[enchant.mutation()];
            if (nameEnd - art.width(rank) >= x + 21) {
                art.right(rank, nameEnd, top + 6, SILVER);
                nameEnd -= art.width(rank) + 4;
            }
        }
        int nameWidth = nameEnd - (x + 21);
        if (nameWidth >= 24) art.text(art.fit(enchant.name(), nameWidth), x + 21, top + 6, WHITE);
        art.right(level, levelEnd, top + 6, GOLD);
    }

    static ItemStack icon(Snapshot pickaxe) {
        if (!hasWorld()) return null;
        if (pickaxe != null) return pickaxe.icon();
        if (previewIcon == null) previewIcon = new ItemStack(Items.IRON_PICKAXE);
        return previewIcon;
    }

    private static String levelLabel(int level) {
        if (level <= 0) return "";
        if (level >= LEVELS.length) return "Lv. " + level;
        if (LEVELS[level] == null) LEVELS[level] = "Lv. " + level;
        return LEVELS[level];
    }
}
