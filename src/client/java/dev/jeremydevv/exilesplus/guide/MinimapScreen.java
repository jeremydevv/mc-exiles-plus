package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class MinimapScreen extends MenuScreen {
    private MenuButton map, pins, size, move;

    MinimapScreen(Screen parent, GuideSession session) { super(parent, session, "Minimap"); }

    @Override void buildContent() {
        var binding = MinimapKey.binding();
        String hint = binding == null || binding.isUnbound() ? "North up, with your heading and trail"
                : "Hold " + binding.getTranslatedKeyMessage().getString() + " to expand";
        map = button(layout.fullRow(0, 4), "Show minimap", () -> changeMap(MinimapHud.settings().toggle()),
                (a, b, hot, active) -> a.feature(b, MenuIcon.MAP, MINT, "Show minimap", hint,
                        MinimapHud.settings().visible() ? End.ON : End.OFF, "", hot, active));
        size = button(layout.fullRow(1, 4), "Map size", () -> changeMap(MinimapHud.settings().resize()),
                (a, b, hot, active) -> a.feature(b, MenuIcon.RANGE, BLUE, "Map size", "Keep the same area in view",
                        End.VALUE, MinimapHud.settings().compact() ? "Compact" : "Full", hot, active));
        pins = button(layout.fullRow(2, 4), "Nearby pins", () -> changeMap(MinimapHud.settings().togglePins()),
                (a, b, hot, active) -> a.feature(b, MenuIcon.PIN, SILVER, "Nearby pins", "Your destination stays visible",
                        MinimapHud.settings().pins() ? End.ON : End.OFF, "", hot, active));
        move = button(layout.fullRow(3, 4), "Move widgets",
                () -> minecraft.gui.setScreen(new MinePlacementScreen(this, session, true)),
                (a, b, hot, active) -> a.feature(b, MenuIcon.DISPLAY, GOLD, "Move widgets", "Drag the map or a mine timer",
                        End.OPEN, "", hot, active));
    }

    private void changeMap(MinimapLayout next) {
        MinimapHud.change(next);
        updateContent();
    }

    @Override void updateContent() {
        var value = MinimapHud.settings();
        map.describe(value.visible() ? "Hide minimap" : "Show minimap", null);
        size.describe(value.compact() ? "Use full size" : "Use compact size", null);
        pins.describe(value.pins() ? "Hide nearby pins" : "Show nearby pins", null);
        move.active = value.visible();
        move.describe("Move widgets", move.active ? "Drag or use the arrow keys. Press R to reset." : "Show the minimap to move it.");
    }

    @Override void drawContent(MenuArt art) { }

    @Override public void removed() {
        if (!MinimapHud.save() && minecraft.player != null)
            minecraft.player.sendSystemMessage(Component.literal("Exiles+ could not save the minimap settings."));
        super.removed();
    }
}
