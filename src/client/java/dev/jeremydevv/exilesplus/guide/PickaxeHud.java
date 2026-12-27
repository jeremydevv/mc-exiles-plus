package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.mines.MineLayout.Bounds;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeCatalog;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Snapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class PickaxeHud {
    private static final int SOCKETS = 8;
    private static final int PLATE = 0xed192020, HEADER = 0xf0262d2d, WELL = 0xff171d1d;
    private static final int DIVIDER = 0xff48544f, EMPTY_SOCKET = 0xff52605a;
    private static final String[] LEVELS = new String[101];
    private static final String[] BONUSES = new String[1000];
    private static ItemStack previewIcon;

    private PickaxeHud() { }

    static int rows(GuideSession session, boolean preview) {
        if (!session.mineLayout().pickaxeVisible()) return 0;
        var pickaxe = session.pickaxe();
        return pickaxe == null ? (preview ? 1 : 0) : Math.clamp(pickaxe.enchantments().size(), 1, SOCKETS);
    }

    static void draw(GuiGraphicsExtractor g, GuideSession session, Bounds b, boolean selected) {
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
        art.text(art.fit(title, b.width() - 34), x + 29, y + 8, WHITE);
        String where = pickaxe == null ? "HUD preview" : pickaxe.held() ? "In hand" : "In inventory";
        art.text(art.fit(where, b.width() - 73), x + 29, y + 19, MUTED);
        if (pickaxe != null && b.width() >= 126) {
            for (int i = 0; i < SOCKETS; i++) {
                int left = end - 43 + 5 * i;
                art.fill(left, y + 17, left + 3, y + 21, i < count ? GOLD : EMPTY_SOCKET);
            }
        }
        art.fill(x + 1, y + 26, end - 1, y + 27, DIVIDER);

        if (count == 0) {
            String empty = pickaxe == null ? "Carry a pickaxe to preview" : "No enchants listed";
            if (b.height() >= 42) art.text(art.fit(empty, b.width() - 12), x + 6, y + 36, SILVER);
            return;
        }
        for (int i = 0; i < Math.min(count, SOCKETS); i++) {
            int top = y + 29 + 14 * i;
            if (top + 12 > bottom - 1) break;
            var enchant = pickaxe.enchantments().get(i);
            if ((i & 1) == 1) art.fill(x + 2, top - 1, end - 2, top + 13, ROW);
            if (!PickaxeCatalog.draw(g, enchant.name(), x + 5, top, 12)) {
                art.fill(x + 8, top + 3, x + 14, top + 9, EMPTY_SOCKET);
                art.fill(x + 9, top + 4, x + 13, top + 8, SILVER);
            }
            String level = levelLabel(enchant.level());
            int levelEnd = end - 6;
            if (enchant.bonus() > 0) {
                int bonus = enchant.bonus();
                if (BONUSES[bonus] == null) BONUSES[bonus] = "+" + bonus;
                String added = BONUSES[bonus];
                art.right(added, levelEnd, top + 6, MINT);
                levelEnd -= art.width(added) + 3;
            }
            int nameWidth = levelEnd - art.width(level) - (x + 21) - 5;
            art.text(art.fit(enchant.name(), nameWidth), x + 21, top + 6, WHITE);
            art.right(level, levelEnd, top + 6, GOLD);
        }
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
