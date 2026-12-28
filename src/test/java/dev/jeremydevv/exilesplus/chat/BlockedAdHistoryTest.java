package dev.jeremydevv.exilesplus.chat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlockedAdHistoryTest {
    private final BlockedAdHistory history = new BlockedAdHistory();
    private final List<GuiMessage> messages = new ArrayList<>();

    private void add(Component original) {
        history.show(original, messages, content -> messages.addFirst(
                new GuiMessage(42, content, null, GuiMessageSource.SYSTEM_CLIENT, null)));
    }

    private ClickEvent button(int index) {
        return messages.get(index).content().getSiblings().getLast().getStyle().getClickEvent();
    }

    @Test void togglesOnlyTheSelectedEntryAndPreservesNativeFormatting() {
        Component original = Component.literal("Offer").withStyle(style -> style.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent.RunCommand("/example"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("hover"))).withInsertion("insert"));
        add(original);
        add(original);
        ClickEvent show = button(1);
        var custom = (ClickEvent.Custom) show;
        var forged = new ClickEvent.Custom(custom.id(), custom.payload());
        assertTrue(BlockedAdHistory.isControl(forged));
        assertFalse(history.toggle(forged, messages));
        assertFalse(BlockedAdHistory.isControl(new ClickEvent.Custom(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("other", "toggle_ad"), custom.payload())));
        assertFalse(BlockedAdHistory.isControl(original.getStyle().getClickEvent()));
        assertTrue(history.toggle(show, messages));
        assertEquals("AD blocked [Show]", messages.getFirst().content().getString());
        GuiMessage expanded = messages.getLast();
        assertEquals("Offer [Hide]", expanded.content().getString());
        assertEquals(42, expanded.addedTime());
        var style = expanded.content().getSiblings().getFirst().getStyle();
        assertEquals(original.getStyle().getColor(), style.getColor());
        assertEquals(original.getStyle(), style);
        var hideStyle = expanded.content().getSiblings().getLast().getStyle();
        assertNull(hideStyle.getInsertion());
        assertNull(hideStyle.getHoverEvent());
        assertTrue(BlockedAdHistory.isControl(hideStyle.getClickEvent()));
        assertTrue(BlockedAdHistory.isControl(show));
        assertFalse(history.toggle(show, messages));
        assertEquals("AD blocked", history.snapshot(messages).getLast().content().getString());
        assertTrue(history.toggle(button(1), messages));
        assertEquals("AD blocked [Show]", messages.getLast().content().getString());
        assertEquals(2, messages.size());
    }

    @Test void preservesTypedChildrenOnlyAfterExplicitReveal() {
        var original = Component.literal("Offer ").append(Component.keybind("key.jump"));
        add(original);
        assertEquals("AD blocked [Show]", messages.getFirst().content().getString());
        assertTrue(history.toggle(button(0), messages));
        var revealed = messages.getFirst().content().getSiblings().getFirst();
        assertNotSame(original, revealed);
        assertEquals(original.getSiblings(), revealed.getSiblings());
        assertTrue(history.toggle(button(0), messages));
        assertEquals("AD blocked [Show]", messages.getFirst().content().getString());
    }

    @Test void evictionAndClearInvalidateButtons() {
        add(Component.literal("Offer"));
        var removed = messages.removeFirst();
        history.prune(messages);
        messages.add(removed);
        assertFalse(history.toggle(button(0), messages));
        add(Component.literal("Second"));
        assertTrue(history.toggle(button(0), messages));
        ClickEvent hide = button(0);
        assertTrue(history.clear(messages));
        assertEquals("AD blocked", messages.getFirst().content().getString());
        assertTrue(BlockedAdHistory.isControl(hide));
        assertFalse(history.toggle(hide, messages));
    }
}
