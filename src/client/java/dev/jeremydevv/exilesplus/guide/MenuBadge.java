package dev.jeremydevv.exilesplus.guide;

import net.minecraft.resources.Identifier;

/** Original pixel art in the Minecraft GUI atlas. */
enum MenuBadge {
    MAP("map"), PLACES("places"), WAYPOINTS("waypoints"), TRAIL("trail");

    static final int SIZE = 15;
    final Identifier sprite;

    MenuBadge(String name) {
        sprite = Identifier.fromNamespaceAndPath("exiles_plus", "menu/" + name);
    }
}
