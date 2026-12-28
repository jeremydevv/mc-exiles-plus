package dev.jeremydevv.exilesplus.inventory;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/** The last complete menu revision before a pickup awaiting the server's cursor update. */
public interface CursorPickup {
    int exilesPlus$pendingPickupRevision();
    void exilesPlus$setPendingPickupRevision(int revision);

    static boolean shouldWait(AbstractContainerMenu menu, int slotId, int button, ContainerInput input) {
        if (input != ContainerInput.PICKUP || (button != 0 && button != 1) || !menu.getCarried().isEmpty()
                || slotId < 0 || slotId >= menu.slots.size()) return false;
        Slot slot = menu.getSlot(slotId);
        if (!slot.hasItem()) return false;
        return switch (slot.getSection()) {
            case INVENTORY, HOTBAR -> true;
            case CONTAINER -> menu instanceof ChestMenu && slot.getClass() == Slot.class;
            default -> false;
        };
    }

    static int clickRevision(int pending, int current) {
        return pending < 0 ? current : pending;
    }
}
