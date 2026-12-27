package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import org.junit.jupiter.api.Test;

class AuctionTextTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static MutableComponent glyph(String font) {
        var id = Identifier.fromNamespaceAndPath("minebounds", font);
        return Component.literal("\ue03e").withStyle(style -> style.withFont(new FontDescription.Resource(id)));
    }

    private static Dialog dialog(Component title, Component external, Component body) {
        var data = new CommonDialogData(title, Optional.ofNullable(external), true, false,
            DialogAction.CLOSE, List.of(new PlainMessage(body, 200)), List.of());
        return new NoticeDialog(data, NoticeDialog.DEFAULT_ACTION);
    }

    @Test
    void recognizesDedicatedFontAndExactTitles() {
        Component layout = glyph("auction_dialog");
        Component other = glyph("ui_titles");
        assertTrue(AuctionText.matches(dialog(layout, null, other)));
        assertTrue(AuctionText.matches(dialog(other, layout, other)));
        assertTrue(AuctionText.matches(dialog(other, null, layout)));
        assertTrue(AuctionText.matches(dialog(Component.literal("Auction House - Page 2"), null, other)));
        assertFalse(AuctionText.matches(dialog(other, null, Component.literal("Auction House"))));
        assertFalse(AuctionText.matches(dialog(Component.literal("Visit the Auction House"), null, other)));
        assertFalse(AuctionText.matches(dialog(glyph("auction_dialog_extra"), null, other)));
    }

    @Test
    void displayStripsOnlyFormattingAndStructuralGlyphs() {
        var label = Component.literal("§a\ue0ff雪\uFFFC\uDB80\uDC00 / Café 🐉 §r1,250.50");
        var click = new net.minecraft.network.chat.ClickEvent.RunCommand("/example");
        label.withStyle(style -> style.withClickEvent(click));
        assertEquals("雪 / Café 🐉 1,250.50", AuctionText.display(label));
        assertEquals("雪 / Café 🐉 1,250.50", AuctionText.display(label.getString()));
        assertSame(click, label.getStyle().getClickEvent());
        assertTrue(label.getString().contains("\ue0ff"));
        assertEquals("§z §", AuctionText.display("§z §"));
        assertEquals("ꜱᴀᴍ", AuctionText.display("ꜱᴀᴍ"));
    }

    @Test
    void displayNormalizesRecognizedSmallCapActions() {
        assertEquals("Search and Filter", AuctionText.display("ꜱᴇᴀʀᴄʜ ᴀɴᴅ ꜰɪʟᴛᴇʀ"));
        assertEquals("Next Page", AuctionText.display("ɴᴇxᴛ ᴘᴀɢᴇ"));
        assertEquals("My Listings", AuctionText.display("ᴍʏ ʟɪꜱᴛɪɴɢꜱ"));
        assertEquals("A mixed-case name", AuctionText.display("A mixed-case name"));
    }

    @Test
    void retainsListingTextAndInteractiveRows() {
        MutableComponent layout = glyph("auction_dialog");
        assertTrue(AuctionText.furniture(layout));
        assertFalse(AuctionText.furniture(Component.empty()));
        var listing = Component.empty().append(layout).append("Sword $1,250");
        assertEquals("Sword $1,250", AuctionText.readable(listing));
        assertFalse(AuctionText.furniture(listing));
        layout.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal("Details"))));
        assertFalse(AuctionText.furniture(layout));
    }
}
