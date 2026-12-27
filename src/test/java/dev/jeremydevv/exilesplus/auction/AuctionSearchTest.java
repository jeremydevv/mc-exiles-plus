package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.input.SingleOptionInput;
import net.minecraft.server.dialog.input.TextInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AuctionSearchTest {
    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void coalescesEditsAndWaitsForFreshCallbacks() {
        var state = new AuctionSearch.Query();
        state.edit("s", 0);
        state.edit("sw", 100);
        assertFalse(state.request(349));
        assertTrue(state.request(350));
        state.edit("swo", 400);
        assertFalse(state.request(750));
        state.submit();
        assertEquals("swo", state.submitted);
        state.edit("sword", 800);
        assertFalse(state.request(1200));
        state.result();
        assertTrue(state.busy());
        assertTrue(state.request(1200));
        state.submit();
        state.result();
        assertFalse(state.busy());
        assertFalse(state.request(2000));
        state.edit("", 2100);
        assertTrue(state.request(2350));
    }

    @Test
    void submitsOnlySearchWithServerDefaults() {
        var label = Component.empty();
        var choice = new SingleOptionInput(100, List.of(
                new SingleOptionInput.Entry("first", Optional.empty(), false),
                new SingleOptionInput.Entry("default", Optional.empty(), true)), label, true);
        var inputs = List.of(new Input("query", new TextInput(100, label, true, "", 32, Optional.empty())),
                new Input("type", choice), new Input("levels", choice));
        var data = new CommonDialogData(Component.literal("Search the Auction House"), Optional.empty(), true,
                false, DialogAction.CLOSE, List.of(), inputs);
        var action = new CustomAll(Identifier.fromNamespaceAndPath("paper", "dialog_click_callback"),
                Optional.of(new CompoundTag()));
        var button = new ActionButton(new CommonButtonData(Component.literal("Search"), 100), Optional.of(action));
        var cancel = new ActionButton(new CommonButtonData(Component.literal("Cancel"), 100), Optional.empty());
        var form = new ConfirmationDialog(data, button, cancel);
        var event = AuctionSearch.search(form, "sword").orElseThrow();
        var payload = (CompoundTag) event.payload().orElseThrow();
        assertEquals("sword", payload.getStringOr("query", ""));
        assertEquals("default", payload.getStringOr("type", ""));
        assertEquals("default", payload.getStringOr("levels", ""));
        assertTrue(AuctionSearch.search(new ConfirmationDialog(data, cancel, button), "sword").isEmpty());
    }
}
