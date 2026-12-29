package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpMenuTest {
    private final MapWarpMenu.Listings page = new MapWarpMenu.Listings();
    private final Object inventory = new Object();
    private final Object server = new Object();

    private void listing(Object container, int slot, String key, String price, String action) {
        if (MapWarpMenu.Listings.serverSlot(container, inventory)) {
            page.add(slot, key, MapWarpPrices.listedPrice(List.of(
                    "Price: " + price, "Distance: 281 blocks", action)));
        }
    }

    @Test void partialRefreshRetainsOnlyUnexpiredQuotesUntilCompleteReplacement() {
        var menu = new MapWarpMenu();
        listing(server, 13, "e", "250", "Left-click to warp");
        listing(server, 14, "f", "350", "Left-click to warp");
        long now = System.nanoTime();
        menu.publish(page, now);
        menu.completeVisit();
        assertTrue(menu.reusable(now + 1));
        assertFalse(menu.reusable(now + 5_000_000_000L));
        assertEquals(250, menu.offer("e", now + 5_000_000_000L).gems().orElseThrow());
        menu.beginRefresh();
        assertEquals(250, menu.offer("e", now + MapWarpMenu.DISPLAY - 1).gems().orElseThrow());
        assertEquals(MapWarp.Status.UNLOCKED, menu.offer("e", now + MapWarpMenu.DISPLAY).status());
        var partial = new MapWarpMenu.Listings();
        partial.add(13, "e", java.util.OptionalLong.of(275));
        menu.publish(partial, now + 1);
        assertEquals(275, menu.offer("e").gems().orElseThrow());
        assertEquals(350, menu.offer("f").gems().orElseThrow());
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("g").status());
        menu.completeVisit();
        assertEquals(MapWarp.Status.UNLOCKED, menu.offer("f").status());
        assertEquals(275, menu.offer("e").gems().orElseThrow());
    }

    @Test void missingRankNeverImpliesLock() {
        listing(server, 25, "q", "1,406", "Left-click to warp");
        listing(server, 26, "r", "1,406", "Left-click to warp");
        assertEquals(25, page.exact("q", 1406));
        assertEquals(26, page.exact("r", 1406));
        assertEquals(MapWarp.Status.UNKNOWN, page.offer("e").status());
        assertEquals(-1, page.exact("e", 1406));
        listing(server, 13, "e", "250", "Left-click to warp");
        assertEquals(13, page.exact("e", 250));
    }

    private static ItemStack mine(String rank, String price) {
        var item = new ItemStack(Holder.direct(Items.PAPER, DataComponentMap.EMPTY));
        item.set(DataComponents.CUSTOM_NAME, Component.literal(rank + " Mine"));
        item.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Price: " + price + " gems"),
                Component.literal("Distance: 20 blocks"),
                Component.literal("Left-click to warp"))));
        return item;
    }

    @Test void fullChestThenDeltaPublishesEAndTracksOnlyCurrentServerSlots() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var player = new Inventory(null, new EntityEquipment());
        var chest = ChestMenu.oneRow(1, player);
        var menu = new MapWarpMenu();
        var title = Component.literal("Warps");
        chest.getSlot(0).set(mine("A", "120"));
        chest.getSlot(9).set(mine("E", "999"));
        assertTrue(menu.inspect(chest, title, player));
        assertFalse(menu.completePage(chest, true));
        menu.contents(chest, chest.slots.size());
        assertTrue(menu.inspect(chest, title, player));
        assertTrue(menu.completePage(chest, true));
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("e").status());
        chest.getSlot(4).set(mine("E", "250"));
        assertTrue(menu.inspect(chest, title, player));
        assertTrue(menu.completePage(chest, true));
        assertEquals(4, menu.exact("e", 250));
        assertEquals(-1, menu.exact("e", 999));
        chest.getSlot(4).set(mine("E", "275"));
        assertTrue(menu.inspect(chest, title, player));
        assertEquals(-1, menu.exact("e", 250));
        assertEquals(4, menu.exact("e", 275));
        menu.beginPageTurn();
        assertFalse(menu.completePage(chest, true));
        assertFalse(menu.inspect(chest, title, player));
        assertEquals(-1, menu.exact("e", 275));
        assertEquals(275, menu.offer("e").gems().orElseThrow());
        var unrelated = ChestMenu.oneRow(2, player);
        unrelated.getSlot(4).set(mine("E", "500"));
        assertFalse(menu.inspect(unrelated, Component.literal("Shop"), player));
        assertEquals(275, menu.offer("e").gems().orElseThrow());
    }

    @Test void explicitLockSupersedesPriorAccessAndSessionResetClearsEvidence() {
        var menu = new MapWarpMenu();
        listing(server, 4, "e", "250", "Left-click to warp");
        menu.publish(page, 0);
        assertEquals(MapWarp.Status.UNLOCKED, menu.offer("e", MapWarpMenu.DISPLAY).status());
        var locked = new MapWarpMenu.Listings();
        locked.add(4, "e", java.util.OptionalLong.empty(), MapWarp.Status.LOCKED);
        menu.publish(locked, 1);
        assertEquals(MapWarp.Status.LOCKED, menu.offer("e", 2).status());
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("e", MapWarpMenu.DISPLAY + 1).status());
        menu.publish(page, 2);
        menu.clear();
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("e", 3).status());
    }

    @Test void detectsInPlaceRepricingAndPageControlChanges() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var item = new net.minecraft.world.item.ItemStack(net.minecraft.core.Holder.direct(
                net.minecraft.world.item.Items.PAPER, net.minecraft.core.component.DataComponentMap.EMPTY));
        var name = net.minecraft.core.component.DataComponents.CUSTOM_NAME;
        item.set(name, net.minecraft.network.chat.Component.literal("Next Page"));
        var previous = item.copy();
        assertFalse(MapWarpMenu.changed(previous, item));
        assertEquals(1, MapWarpMenu.navigation(new net.minecraft.world.item.ItemStack[]{previous}));
        item.set(name, net.minecraft.network.chat.Component.literal("Previous Page"));
        assertTrue(MapWarpMenu.changed(previous, item));
        assertEquals(2, MapWarpMenu.navigation(new net.minecraft.world.item.ItemStack[]{item}));
        item.setCount(0);
        assertTrue(MapWarpMenu.changed(previous, item));
    }

    @Test void onlyExactCurrentServerSlot() {
        listing(inventory, 54, "a", "1,406", "Left-click to warp");
        assertEquals(-1, page.exact("a", 1406));
        listing(server, 8, "a", "1,406", "Left-click to warp");
        listing(server, 3, "f", "Free", "Left-click to warp");
        assertEquals(8, page.exact("a", 1406));
        assertEquals(-1, page.exact("a", 1405));
        assertEquals(3, page.exact("f", 0));
        assertEquals(-1, page.exact("a", 0));
    }

    @Test void lockedQCannotUseThePricedPSlotEvenAtTheSameAmount() {
        listing(server, 4, "p", "1,406", "Left-click to warp");
        var lore = List.of("Price: 1,406 gems", "Distance: 20 blocks", "Left-click to warp", "ʟᴏᴄᴋᴇᴅ");
        page.add(5, "q", MapWarpPrices.listedPrice("q", lore), MapWarpPrices.blocked(lore));
        assertEquals("Mine Q · Locked", page.offer("q").warning());
        assertEquals(-1, page.exact("q", 1406));
        assertEquals(4, page.exact("p", 1406));
        var fresh = new MapWarpMenu.Listings();
        fresh.add(7, "q", java.util.OptionalLong.of(1406));
        assertEquals(7, fresh.exact("q", 1406));
        assertEquals(-1, fresh.exact("p", 1406));
        assertEquals(-1, fresh.exact("q", 1407));
        var clicks = new java.util.ArrayList<Integer>();
        assertFalse(MapWarpRefresh.dispatch(page.exact("q", 1406), () -> true, clicks::add));
        assertFalse(MapWarpRefresh.dispatch(fresh.exact("q", 1407), () -> true, clicks::add));
        assertFalse(MapWarpRefresh.dispatch(fresh.exact("q", 1406), () -> false, clicks::add));
        assertTrue(clicks.isEmpty());
        assertTrue(MapWarpRefresh.dispatch(fresh.exact("q", 1406), () -> true, clicks::add));
        assertEquals(List.of(7), clicks);
    }

    @Test void absenceIsDistinctFromExplicitLocksAndIncompleteListings() {
        var menu = new MapWarpMenu();
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("q").status());
        menu.completeVisit();
        assertEquals(MapWarp.Status.NOT_LISTED, menu.offer("q").status());
        menu.beginRefresh();
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("q").status());
        assertEquals(MapWarp.Status.LOCKED, MapWarpPrices.blocked(List.of("Not unlocked")));
        assertEquals(MapWarp.Status.UNAVAILABLE, MapWarpPrices.blocked(List.of("Unavailable")));
        assertEquals(MapWarp.Status.UNKNOWN, MapWarpPrices.blocked(List.of("Price: 100 gems")));
        assertTrue(MapWarpPrices.listedPrice("spawn", List.of("Price: Free", "Locked", "Left-click to warp")).isEmpty());
    }

    @Test void incompleteAndReversePagesCannotEstablishAbsence() {
        assertFalse(page.complete(true, -1));
        listing(server, 8, "b", "1,406", "Left-click to warp");
        assertFalse(page.complete(true, 3));
        assertFalse(page.complete(false, -1));
        assertTrue(page.complete(true, -1));
        assertTrue(page.complete(false, 3));
        page.add(9, "a", java.util.OptionalLong.empty());
        assertFalse(page.complete(true, -1));
    }

    @Test void duplicateAndLockedEntriesFailClosed() {
        listing(server, 1, "a", "1,406", "Left-click to warp");
        listing(server, 2, "a", "1,406", "Left-click to warp");
        listing(server, 4, "j", "Free", "Locked");
        assertEquals(-1, page.exact("a", 1406));
        assertEquals(-1, page.exact("j", 0));
        assertEquals(-1, page.exact("j", -1));
    }
}
