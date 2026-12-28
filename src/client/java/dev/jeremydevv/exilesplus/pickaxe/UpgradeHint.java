package dev.jeremydevv.exilesplus.pickaxe;

import java.util.function.DoubleSupplier;
import dev.jeremydevv.exilesplus.guide.MenuArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.Identifier;

/** A footer measured and positioned with the server's item tooltip. */
record UpgradeHint(DoubleSupplier progress, boolean hasIcon) implements ClientTooltipComponent {
    private static final Identifier RIGHT_MOUSE = Identifier.fromNamespaceAndPath(
            "minebounds", "textures/hud/map_controls/rmb.png");
    private static final String TAP = "ᴜᴘɢʀᴀᴅᴇ ᴏɴᴇ";
    private static final String HOLD = "ʜᴏʟᴅ ꜰᴏʀ ᴍᴀx";

    UpgradeHint(DoubleSupplier progress) {
        this(progress, Minecraft.getInstance().getResourceManager().getResource(RIGHT_MOUSE).isPresent());
    }

    @Override public int getHeight(Font font) { return 24; }
    @Override public int getWidth(Font font) { return 24 + Math.max(font.width(TAP), font.width(HOLD)); }

    @Override public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
        var fill = progress.getAsDouble();
        if (hasIcon) {
            g.blit(GuiPipeline.TEXTURED, RIGHT_MOUSE, x + 2, y + 3, 0, 0, 10, 14, 19, 26, 19, 26);
        } else {
            g.text(font, "RMB", x, y + 6, MenuArt.SILVER, false);
        }
        int label = x + 22;
        g.text(font, TAP, label, y, MenuArt.SILVER, false);
        g.text(font, HOLD, label, y + 10, fill >= 0 ? MenuArt.GOLD : 0xffbc93ff, false);
        if (fill >= 0) {
            int length = font.width(HOLD);
            g.fill(label, y + 19, label + length, y + 21, 0xff334147);
            g.fill(label, y + 19, label + (int)Math.round(length * fill), y + 21, MenuArt.GOLD);
        }
    }
}
