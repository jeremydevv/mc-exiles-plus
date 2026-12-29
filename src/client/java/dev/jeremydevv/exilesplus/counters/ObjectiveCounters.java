package dev.jeremydevv.exilesplus.counters;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Snapshot of the player's carried objectives, in hotbar then main-inventory order. */
public final class ObjectiveCounters {
    private static final class Slot {
        ItemStack stack;
        boolean incomplete;
        boolean empty;
        Identifier model;
        Component name;
        ItemLore lore;
        ObjectiveItem objective;
        String line;

        boolean update(ItemStack stack) {
            var nextModel = stack.get(DataComponents.ITEM_MODEL);
            var nextName = stack.get(DataComponents.CUSTOM_NAME);
            if (nextName == null) nextName = stack.get(DataComponents.ITEM_NAME);
            var nextLore = stack.get(DataComponents.LORE);
            if (!incomplete && empty == stack.isEmpty() && stack == this.stack && nextModel == model && nextName == name && nextLore == lore)
                return false;
            boolean sameItem = stack == this.stack && Objects.equals(nextModel, model) && Objects.equals(nextName, name);
            this.stack = stack;
            empty = stack.isEmpty();
            model = nextModel;
            name = nextName;
            lore = nextLore;
            var nextItem = empty ? null : ObjectiveItem.identify(
                    model == null ? "" : model.toString(), name == null ? "" : name.getString());
            String nextLine = nextItem == null || lore == null ? null
                    : ObjectiveProgress.read(nextItem, lore.lines().stream().map(Component::getString).toList());
            // One polling interval only, for the identical stack with temporarily absent lore.
            if (!incomplete && sameItem && nextItem == objective && line != null
                    && (lore == null || lore.lines().isEmpty())) {
                incomplete = true;
                return false;
            }
            incomplete = false;
            boolean changed = nextItem != objective || !Objects.equals(line, nextLine);
            objective = nextItem;
            line = nextLine;
            return changed;
        }
    }

    private final Slot[] slots = new Slot[Inventory.INVENTORY_SIZE];
    private List<String> maps = List.of(), contracts = List.of();
    private int cooldown;

    public ObjectiveCounters() {
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
    }

    public List<String> lines(CounterKind kind) {
        return kind == CounterKind.MAP ? maps : contracts;
    }

    public void clear() {
        for (var slot : slots) slot.update(ItemStack.EMPTY);
        maps = contracts = List.of();
        cooldown = 0;
    }

    public void tick(Inventory inventory) {
        if (cooldown-- > 0) return;
        cooldown = 4;
        boolean changed = false;
        for (int i = 0; i < slots.length; i++) changed |= slots[i].update(inventory.getItem(i));
        if (!changed) return;
        var seen = EnumSet.noneOf(ObjectiveItem.class);
        var mapLines = new ArrayList<String>();
        var contractLines = new ArrayList<String>();
        for (var slot : slots) {
            if (slot.line == null || (slot.objective != ObjectiveItem.ELDER && !seen.add(slot.objective))) continue;
            (slot.objective.kind == CounterKind.MAP ? mapLines : contractLines).add(slot.line);
        }
        maps = List.copyOf(mapLines);
        contracts = List.copyOf(contractLines);
    }
}
