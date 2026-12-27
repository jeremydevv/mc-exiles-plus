package dev.jeremydevv.exilesplus.chat;

import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ChatTypeDecoration;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReceivedChatTest {
    @Test void extractsOnlyTheDisplayedBodyFromChatDecorations() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var decoration = ChatTypeDecoration.withSender("chat.type.text");
        var type = new ChatType(decoration, decoration);
        var sender = Component.literal("ShopKeeper");
        var bound = new ChatType.Bound(Holder.direct(type), sender, Optional.empty());
        var displayed = bound.decorate(Component.literal("where is the mine?"));
        assertEquals(new ChatLine(ChatCategory.PUBLIC, "where is the mine?"), ReceivedChat.player(displayed, bound, true));

        var formatted = bound.decorate(Component.literal("< me » [Nick Head] Nick > selling a pickaxe"));
        assertEquals(new ChatLine(ChatCategory.PRIVATE, "selling a pickaxe"), ReceivedChat.player(formatted, bound, false));
    }
}
