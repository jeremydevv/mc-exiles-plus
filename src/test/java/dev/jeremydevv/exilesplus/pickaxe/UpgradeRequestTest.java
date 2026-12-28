package dev.jeremydevv.exilesplus.pickaxe;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class UpgradeRequestTest {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ClickEvent callback(int id) {
        return new ClickEvent.Custom(Identifier.fromNamespaceAndPath("paper", "click_callback"), Optional.of(IntTag.valueOf(id)));
    }

    private static Component button(char glyph, ClickEvent action) {
        var font = new FontDescription.Resource(Identifier.fromNamespaceAndPath("minebounds", "loadout"));
        return Component.literal(String.valueOf(glyph)).withStyle(style -> style.withFont(font).withClickEvent(action));
    }

    private static EnchantLoadout detail(int level, int purchaseId, String heading) {
        var socket = new ItemStack(Holder.direct(Items.PAPER, DataComponentMap.EMPTY));
        socket.set(DataComponents.CUSTOM_NAME, Component.literal("Tier I  ᴛᴏᴘ ᴜᴘ"));
        socket.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("ᴄᴜʀʀᴇɴᴛ ʟᴇᴠᴇʟ: " + level + " (+3)"))));
        var tile = new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(socket));
        var canvas = Component.empty()
                .append(button('\ue133', callback(1)).copy().withStyle(style -> style.withHoverEvent(tile)))
                .append(button('\ue125', callback(2)).copy().withStyle(style -> style.withHoverEvent(tile)))
                .append(Component.literal(heading)).append(Component.literal(level + " / 100"))
                .append(Component.literal("ʟᴇᴠᴇʟ " + level + " → " + (level + 1)))
                .append(Component.literal("ᴜᴘɢʀᴀᴅᴇ"))
                .append(button('\ue168', callback(purchaseId))).append(button('\ue154', callback(3)));
        var frame = new ItemStack(Holder.direct(Items.PAPER, DataComponentMap.EMPTY));
        frame.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(),
                List.of("top_up", "", "", "", "", "", "", "", "", ""), List.of()));
        return new EnchantLoadout(new ItemBody(ItemStackTemplate.fromNonEmptyStack(frame),
                Optional.of(new PlainMessage(canvas, 425)), false, false, 1, 251));
    }

    @Test void holdUsesTheNewServerButtonForEachConfirmedLevelAndStopsAtCap() {
        var first = detail(98, 10, "ᴛᴏᴘ ᴜᴘ");
        assertEquals(1, first.sockets.size());
        assertFalse(first.hints.containsKey(callback(2)));
        var purchase = UpgradeRequest.start(first, first.sockets.get(callback(1)), true);
        assertEquals(callback(10), purchase.click());
        var second = purchase.next(detail(99, 11, "ᴛᴏᴘ ᴜᴘ"));
        assertEquals(callback(11), second.click());
        var capped = detail(100, 12, "ᴛᴏᴘ ᴜᴘ");
        assertTrue(capped.hints.isEmpty());
        assertEquals(UpgradeRequest.Reply.FINISHED, second.next(capped).reply());
        assertEquals(callback(3), second.next(capped).click());
    }

    @Test void tapReturnsAfterOneLevelAndHoldStopsOnARefusalOrUnexpectedResponse() {
        var first = detail(50, 10, "ᴛᴏᴘ ᴜᴘ");
        var socket = first.sockets.get(callback(1));
        var tap = UpgradeRequest.start(first, socket, false);
        assertEquals(UpgradeRequest.Reply.FINISHED, tap.next(detail(51, 11, "ᴛᴏᴘ ᴜᴘ")).reply());
        var hold = UpgradeRequest.start(first, socket, true);
        assertNull(hold.next(detail(50, 11, "ᴛᴏᴘ ᴜᴘ")));
        assertNull(hold.next(detail(52, 11, "ᴛᴏᴘ ᴜᴘ")));
        assertNull(detail(50, 11, "Overclock").buy(socket));
    }
}
