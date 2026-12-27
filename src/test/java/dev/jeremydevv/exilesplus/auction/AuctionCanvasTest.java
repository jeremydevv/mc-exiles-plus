package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AuctionCanvasTest {
    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Component run(String font, String text) {
        var id = Identifier.fromNamespaceAndPath("minebounds", font);
        return Component.literal(text).withStyle(style -> style.withFont(new FontDescription.Resource(id)));
    }

    private static Component surface(String glyph, int action, HoverEvent hover) {
        var id = Identifier.fromNamespaceAndPath("example", "select");
        var click = new ClickEvent.Custom(id, Optional.of(IntTag.valueOf(action)));
        return run("auction_dialog", glyph).copy().withStyle(style -> style.withClickEvent(click).withHoverEvent(hover));
    }

    @Test
    void groupsRepeatedTargetsAndPreservesDistinctActionsWithIdenticalLabels() {
        var item = new HoverEvent.ShowItem(new ItemStackTemplate(Items.DIAMOND));
        var control = new HoverEvent.ShowText(Component.literal("Next page"));
        var source = Component.empty()
                .append(run("dialog_text/n31", "BROWSE"))
                .append(surface("\ue007", 1, control))
                .append(surface("\ue007", 1, control))
                .append(run("dialog_text/n31", "SELL"))
                .append(surface("\ue007", 2, control))
                .append(run("dialog_text/n48", "1/2"))
                .append(run("dialog_text/n66", "1,250"))
                .append(run("dialog_text/n63", "Diamond"))
                .append(run("dialog_text/s73", "by \ue0ff"))
                .append(run("auction_dialog", "\ue0ff"))
                .append(run("dialog_text/s73", "Example - 4m ago"))
                .append(surface("\ue016", 3, item))
                .append(surface("\ue016", 3, item))
                .append(run("dialog_text/n84", "1,250"))
                .append(run("dialog_text/n81", "Diamond"))
                .append(surface("\ue01d", 4, item))
                .append(surface("\ue000", 5, control))
                .append(surface("\ue016", 3, item).copy().withStyle(style -> style.withFont(FontDescription.DEFAULT)))
                .append(Component.literal("\ufffc").withStyle(style -> style.withHoverEvent(item)));
        var result = AuctionCanvas.decode(source).orElseThrow();
        assertEquals(2, result.tabs().size());
        assertEquals("1/2", result.page().getString());
        assertEquals(2, result.entries().size());
        var first = result.entries().getFirst();
        assertEquals("Diamond", first.title().getString());
        assertEquals("1,250", first.price().getString());
        assertEquals("by Example - 4m ago", first.detail().getString());
        assertSame(item, first.hover());
        assertNotEquals(first.click(), result.entries().getLast().click());
        assertEquals("Next page", result.pagination().getFirst().title().getString());
    }

    @Test
    void decodesSellInventoryWithDisabledItemsAndActiveTab() {
        var tooltip = new HoverEvent.ShowText(Component.literal("Bound item\nCannot be traded"));
        var item = new HoverEvent.ShowItem(new ItemStackTemplate(Items.DIAMOND));
        var source = Component.empty()
                .append(run("auction_dialog", "\ue001"))
                .append(run("dialog_text/n31", "SELL"))
                .append(surface("\ue007", 1, tooltip))
                .append(run("dialog_text/n48", "Select an item"))
                .append(run("auction_dialog", "\ue016").copy().withStyle(style -> style.withHoverEvent(tooltip)))
                .append(surface("\ue01d", 2, item))
                .append(run("dialog_text/n138", "Disabled items cannot be sold"));
        var result = AuctionCanvas.decode(source).orElseThrow();
        assertTrue(result.tabs().getFirst().active());
        assertEquals("Select an item", result.heading().getString());
        assertEquals("Disabled items cannot be sold", result.note().getString());
        assertEquals(2, result.entries().size());
        assertNull(result.entries().getFirst().click());
        assertEquals("Bound item", result.entries().getFirst().title().getString());
        assertEquals("Cannot be traded", result.entries().getFirst().detail().getString());
        assertNotNull(result.entries().getLast().click());
        assertFalse(result.entries().getLast().title().getString().isBlank());
    }

    @Test
    void preservesSearchCallbacksButShowsOnlyOneButtonPerAction() {
        var search = new HoverEvent.ShowText(Component.literal("ꜱᴇᴀʀᴄʜ ᴀɴᴅ ꜰɪʟᴛᴇʀ"));
        var clear = new HoverEvent.ShowText(Component.literal("Clear search"));
        var source = Component.empty()
                .append(run("dialog_text/n48", "Search or filter..."))
                .append(surface("\ue00b", 1, search))
                .append(surface("\ue00c", 2, search))
                .append(surface("\ue00d", 3, search))
                .append(surface("\ue00d", 4, clear));
        var controls = AuctionCanvas.decode(source).orElseThrow().controls();
        assertEquals(2, controls.size());
        assertEquals(2, controls.getFirst().alternateSurfaces().size());
        assertEquals("Clear search", controls.getLast().title().getString());
    }

    @Test
    void keepsEmptyManagementMessagesInOrder() {
        var source = Component.empty()
                .append(run("auction_dialog", "\ue001"))
                .append(run("dialog_text/n31", "MY LISTINGS"))
                .append(surface("\ue007", 1, new HoverEvent.ShowText(Component.literal("Manage"))))
                .append(run("dialog_text/n48", "No listings"))
                .append(run("dialog_text/n84", "First line"))
                .append(run("dialog_text/n102", "Second line"));
        var result = AuctionCanvas.decode(source).orElseThrow();
        assertEquals("No listings", result.heading().getString());
        assertEquals("First line\nSecond line", result.note().getString());
        assertTrue(result.entries().isEmpty());
    }

    @Test
    void keepsPurchasePreviewSeparateFromSingleBuyAction() {
        var item = new HoverEvent.ShowItem(new ItemStackTemplate(Items.DIAMOND));
        var source = Component.empty()
                .append(surface("\ue000", 1, new HoverEvent.ShowText(Component.literal("Back"))))
                .append(run("dialog_text/n48", "Confirm purchase"))
                .append(run("dialog_text/n63", "Diamond"))
                .append(run("dialog_text/s73", "by Example"))
                .append(run("auction_dialog", "\ue016").copy().withStyle(style -> style.withHoverEvent(item)))
                .append(run("auction_dialog", "\ue016").copy().withStyle(style -> style.withHoverEvent(item)))
                .append(run("dialog_text/n84", "Price"))
                .append(run("dialog_text/n84", "1,250"))
                .append(run("dialog_text/n102", "Your gems"))
                .append(run("dialog_text/n102", "3,000"))
                .append(run("dialog_text/n120", "After"))
                .append(run("dialog_text/n120", "1,750"))
                .append(run("dialog_text/n138", "BUY"))
                .append(surface("\ue032", 2, new HoverEvent.ShowText(Component.literal("Buy"))));
        var result = AuctionCanvas.decode(source).orElseThrow();
        var review = result.review().orElseThrow();
        assertEquals("1,250", review.price().getString());
        assertEquals("3,000", review.balance().getString());
        assertEquals("1,750", review.after().getString());
        assertEquals(1, result.entries().size());
        var listing = result.entries().getFirst();
        assertSame(item, listing.hover());
        assertNull(listing.click());
        assertEquals(review.price(), listing.price());
        assertEquals(1, result.actions().size());
        assertEquals("BUY", result.actions().getFirst().title().getString());
        assertNotNull(result.actions().getFirst().click());
        assertEquals("Back", result.controls().getFirst().title().getString());
    }

    @Test
    void keepsOtherConfirmationAmountsAndActionsWithoutAssumingPurchase() {
        var source = Component.empty()
                .append(run("auction_dialog", "\ue001"))
                .append(run("dialog_text/n31", "SELL"))
                .append(run("dialog_text/n48", "Confirm listing"))
                .append(run("dialog_text/n84", "Fee"))
                .append(run("dialog_text/n84", "100"))
                .append(run("dialog_text/n138", "List"))
                .append(surface("\ue032", 1, new HoverEvent.ShowText(Component.literal("List"))));
        var result = AuctionCanvas.decode(source).orElseThrow();
        assertTrue(result.review().isEmpty());
        assertTrue(result.tabs().getFirst().active());
        assertEquals("Fee 100", result.note().getString());
        assertEquals("List", result.actions().getFirst().title().getString());
    }

    @Test
    void rejectsOrdinaryRichTextAndEmptyDecorations() {
        assertTrue(AuctionCanvas.decode(Component.literal("Auction House")).isEmpty());
        assertTrue(AuctionCanvas.decode(run("auction_dialog", "\ue03e")).isEmpty());
    }
}
