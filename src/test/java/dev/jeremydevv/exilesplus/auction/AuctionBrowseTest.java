package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class AuctionBrowseTest {
    private static final String PRICIEST = "ꜱᴏʀᴛ: ᴘʀɪᴄɪᴇꜱᴛ ꜰɪʀꜱᴛ\n→ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ ɴᴇᴡᴇꜱᴛ ꜰɪʀꜱᴛ";
    private static final String NEWEST = "ꜱᴏʀᴛ: ɴᴇᴡᴇꜱᴛ ꜰɪʀꜱᴛ\n→ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ ᴄʜᴇᴀᴘᴇꜱᴛ ꜰɪʀꜱᴛ";

    private static ClickEvent.Custom callback(int id) {
        return new ClickEvent.Custom(Identifier.fromNamespaceAndPath("paper", "click_callback"),
                Optional.of(IntTag.valueOf(id)));
    }

    private static AuctionCanvas board(String mode, String tip, int callback, String filter, String page) {
        var empty = Component.empty();
        var tab = new AuctionCanvas.Entry(Component.literal("BROWSE"), empty, empty, null, null, true);
        var sort = new AuctionCanvas.Entry(Component.literal(mode), empty, empty, callback(callback),
                new HoverEvent.ShowText(Component.literal(tip)));
        var search = new AuctionCanvas.Entry(Component.literal(filter), empty, empty, callback(999), null);
        return new AuctionCanvas(List.of(tab), List.of(search, sort), List.of(), List.of(),
                Component.literal(page), empty, empty, List.of(), Optional.empty());
    }

    private static AuctionCanvas board(String mode, String tip, int callback) {
        return board(mode, tip, callback, "Search or filter...", "1/100");
    }

    @Test void followsOnlyTheVerifiedCycleWithFreshCallbacks() {
        var sort = new AuctionBrowse.Sort();
        sort.accept(board("PRICIEST", PRICIEST, 10));
        assertEquals(callback(10), sort.request(10).orElseThrow());
        assertTrue(sort.busy());
        assertTrue(sort.request(20).isEmpty());
        sort.accept(board("NEWEST", NEWEST, 11));
        assertEquals(callback(11), sort.request(30).orElseThrow());
        sort.accept(board("CHEAPEST", "", 12));
        assertFalse(sort.busy());
        assertTrue(sort.request(40).isEmpty());
    }

    @Test void doesNotRetryOnTimeoutReplayOrUnexpectedResponse() {
        var sort = new AuctionBrowse.Sort();
        sort.accept(board("PRICIEST", PRICIEST, 10));
        sort.request(10);
        assertTrue(sort.request(6010).isEmpty());
        assertFalse(sort.busy());
        sort.accept(board("PRICIEST", PRICIEST, 10));
        assertFalse(sort.busy());
        sort.accept(board("NEWEST", NEWEST, 11));
        sort.request(7010);
        sort.accept(board("PRICIEST", PRICIEST, 12));
        assertFalse(sort.busy());
    }

    @Test void ignoresOtherPagesFiltersAndUnverifiedActions() {
        var sort = new AuctionBrowse.Sort();
        sort.accept(board("NEWEST", NEWEST, 10, "Sword", "1/3"));
        assertFalse(sort.busy());
        sort.accept(board("NEWEST", NEWEST, 10, "Search or filter...", "2/3"));
        assertFalse(sort.busy());
        sort.accept(board("NEWEST", PRICIEST, 10));
        assertFalse(sort.busy());
        sort.accept(board("CHEAPEST", NEWEST, 10));
        assertFalse(sort.busy());
    }
}
