package dev.jeremydevv.exilesplus.inventory;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.HashedStack;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static net.minecraft.world.inventory.ContainerInput.PICKUP;
import static org.junit.jupiter.api.Assertions.*;

class CursorPickupTest {
    @BeforeAll static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ChestMenu chest() {
        return ChestMenu.oneRow(1, new Inventory(null, new EntityEquipment()));
    }

    private static ItemStack stone(int count) {
        var components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
        return new ItemStack(Holder.direct(Items.STONE, components), count);
    }

    @Test void silentRejectionLeavesEverySourceIntact() {
        var menu = chest();
        for (int slot : List.of(0, 9, 36)) {
            menu.getSlot(slot).set(stone(5));
            for (int button : List.of(0, 1)) {
                assertTrue(CursorPickup.shouldWait(menu, slot, button, PICKUP));
                assertTrue(menu.getCarried().isEmpty());
                assertEquals(5, menu.getSlot(slot).getItem().getCount());
            }
        }
    }

    @Test void acceptedPickupsDeliverWholeAndRoundedUpHalfStacks() {
        for (int button : List.of(0, 1)) {
            var sync = new MenuSync();
            sync.pickup(button);
            int taken = button == 0 ? 5 : 3;
            assertEquals(5 - taken, sync.client.getSlot(0).getItem().getCount());
            assertTrue(sync.client.getCarried().isEmpty());
            sync.client.setCarried(sync.cursor);
            assertEquals(taken, sync.client.getCarried().getCount());
            assertFalse(CursorPickup.shouldWait(sync.client, 1, 0, PICKUP));
        }
    }

    @Test void rapidFollowupDuringSplitDeliveryRequestsFullState() {
        var sync = new MenuSync();
        int pending = sync.client.getStateId();
        sync.pickup(1);
        int current = sync.client.getStateId();
        assertEquals(sync.server.getStateId(), current);
        assertNotEquals(current, pending);
        // The server compares the click revision before processing the next action.
        int revision = CursorPickup.clickRevision(pending, current);
        assertNotEquals(sync.server.getStateId(), revision);
        sync.server.broadcastFullState();
        assertEquals(3, sync.client.getCarried().getCount());
        assertEquals(2, sync.client.getSlot(0).getItem().getCount());
        assertEquals(sync.client.getStateId(), CursorPickup.clickRevision(-1, sync.client.getStateId()));
    }

    @Test void placementDragOutsideAndOtherActionsKeepVanillaPrediction() {
        var menu = chest();
        menu.getSlot(0).set(stone(5));
        assertFalse(CursorPickup.shouldWait(menu, 1, 0, PICKUP));
        assertFalse(CursorPickup.shouldWait(menu, -999, 0, PICKUP));
        assertFalse(CursorPickup.shouldWait(menu, menu.slots.size(), 0, PICKUP));
        assertFalse(CursorPickup.shouldWait(menu, 0, 2, PICKUP));
        assertFalse(CursorPickup.shouldWait(menu, 0, 0, ContainerInput.QUICK_CRAFT));
        assertFalse(CursorPickup.shouldWait(menu, 0, 0, ContainerInput.QUICK_MOVE));
        menu.setCarried(stone(1));
        assertFalse(CursorPickup.shouldWait(menu, 0, 0, PICKUP));
        assertFalse(CursorPickup.shouldWait(menu, 1, 1, PICKUP));
    }

    // Use vanilla remote-slot tracking and broadcasts. Hold the cursor packet back
    // to exercise the interval between the slot revision and the cursor update.
    private static final class MenuSync implements ContainerSynchronizer {
        final ChestMenu server = chest();
        final ChestMenu client = chest();
        ItemStack cursor;

        MenuSync() {
            server.getSlot(0).set(stone(5));
            server.setSynchronizer(this);
        }

        void pickup(int button) {
            assertTrue(CursorPickup.shouldWait(client, 0, button, PICKUP));
            var source = server.getSlot(0);
            int count = source.getItem().getCount();
            server.setCarried(source.safeTake(button == 0 ? count : (count + 1) / 2, count, null));
            server.setRemoteCarried(HashedStack.EMPTY);
            server.broadcastChanges();
            assertNotNull(cursor);
        }

        @Override public RemoteSlot createSlot() {
            return new RemoteSlot.Synchronized(null);
        }

        @Override public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> slots,
                                              ItemStack carried, int[] data) {
            client.initializeContents(menu.incrementStateId(), slots, carried);
        }

        @Override public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            client.setItem(slot, menu.incrementStateId(), stack);
        }

        @Override public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
            cursor = stack;
        }

        @Override public void sendDataChange(AbstractContainerMenu menu, int index, int value) {
            fail("Unexpected chest data update");
        }
    }
}
