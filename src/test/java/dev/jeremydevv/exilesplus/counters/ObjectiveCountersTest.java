package dev.jeremydevv.exilesplus.counters;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ObjectiveCountersTest {
    @Test void incompleteLoreGetsOnePollOnlyForTheSameStack() {
        var inventory = new Inventory(null, new EntityEquipment());
        var counters = new ObjectiveCounters();
        var map = item("weathered_treasure_map", "10/100");
        inventory.setItem(0, map);
        counters.tick(inventory);
        map.remove(DataComponents.LORE);
        tickUntilObserved(counters, inventory);
        assertEquals(List.of("Weathered  10/100 · 10%"), counters.lines(CounterKind.MAP));
        tickUntilObserved(counters, inventory);
        assertTrue(counters.lines(CounterKind.MAP).isEmpty());
        map.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("20/100"))));
        tickUntilObserved(counters, inventory);
        assertEquals(List.of("Weathered  20/100 · 20%"), counters.lines(CounterKind.MAP));
        inventory.setItem(0, item("weathered_treasure_map", ""));
        tickUntilObserved(counters, inventory);
        assertTrue(counters.lines(CounterKind.MAP).isEmpty());
    }
    @Test void followsCountChangesOnTheSameStack() {
        var inventory = new Inventory(null, new EntityEquipment());
        var counters = new ObjectiveCounters();
        var map = item("weathered_treasure_map", "10/100");
        inventory.setItem(0, map);
        counters.tick(inventory);
        map.setCount(0);
        tickUntilObserved(counters, inventory);
        assertTrue(counters.lines(CounterKind.MAP).isEmpty());
        map.setCount(1);
        tickUntilObserved(counters, inventory);
        assertEquals(List.of("Weathered  10/100 · 10%"), counters.lines(CounterKind.MAP));
    }

    @BeforeAll static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void followsServerItemChangesInCarriedSlotOrderAndClearsOnLeave() {
        var inventory = new Inventory(null, new EntityEquipment());
        var counters = new ObjectiveCounters();
        var map = item("weathered_treasure_map", "Progress: 475 / 1,900 blocks");
        inventory.setItem(9, map);
        inventory.setItem(0, item("elder_treasure_map", "128/4,000"));
        inventory.setItem(24, item("scholars_mining_contract", "Blocks mined: 500/2,500"));
        counters.tick(inventory);
        var original = counters.lines(CounterKind.MAP);
        assertEquals(List.of("Elder  128/4,000 · 3.2%", "Weathered  475/1,900 · 25%"), original);
        assertEquals(List.of("Scholar  500/2,500 · 20%"), counters.lines(CounterKind.CONTRACT));
        tickUntilObserved(counters, inventory);
        assertSame(original, counters.lines(CounterKind.MAP));

        map.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Progress: 570 / 1,900 blocks"))));
        inventory.setItem(0, ItemStack.EMPTY);
        tickUntilObserved(counters, inventory);
        assertEquals(List.of("Weathered  570/1,900 · 30%"), counters.lines(CounterKind.MAP));
        counters.clear();
        assertTrue(counters.lines(CounterKind.MAP).isEmpty());
        assertTrue(counters.lines(CounterKind.CONTRACT).isEmpty());
        counters.tick(inventory);
        assertEquals(1, counters.lines(CounterKind.MAP).size());
    }

    @Test void showsEachCarriedElderMapsOwnTargetAndFollowsReplacements() {
        var inventory = new Inventory(null, new EntityEquipment());
        var counters = new ObjectiveCounters();
        inventory.setItem(1, item("elder_treasure_map", "Mine Andesite: 25%"));
        inventory.setItem(9, item("elder_treasure_map", "Mine Redstone Ore: 0%"));
        counters.tick(inventory);
        assertEquals(List.of("Elder · Andesite  25%", "Elder · Redstone Ore  0%"), counters.lines(CounterKind.MAP));

        inventory.setItem(1, item("elder_treasure_map", "Mine Cobalt: 25%"));
        inventory.setItem(9, ItemStack.EMPTY);
        tickUntilObserved(counters, inventory);
        assertEquals(List.of("Elder · Cobalt  25%"), counters.lines(CounterKind.MAP));
    }

    private static void tickUntilObserved(ObjectiveCounters counters, Inventory inventory) {
        for (int i = 0; i < 5; i++) counters.tick(inventory);
    }

    private static ItemStack item(String model, String lore) {
        var item = new ItemStack(Holder.direct(Items.PAPER, DataComponentMap.EMPTY));
        item.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("nexo", model));
        item.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(lore))));
        return item;
    }
}
