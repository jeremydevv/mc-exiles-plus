package dev.jeremydevv.exilesplus.chat;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ChatTypeDecoration;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Read the text Fabric is about to display, including any Minecraft text filtering. */
public final class ReceivedChat {
    private ReceivedChat() {}

    public static ChatLine player(Component displayed, ChatType.Bound parameters, boolean signedMessage) {
        var type = parameters.chatType();
        var decoration = type.value().chat();
        String body = content(displayed, decoration);
        if (type.is(ChatType.MSG_COMMAND_INCOMING) || type.is(ChatType.MSG_COMMAND_OUTGOING)
                || type.is(ChatType.TEAM_MSG_COMMAND_INCOMING) || type.is(ChatType.TEAM_MSG_COMMAND_OUTGOING)) {
            return new ChatLine(ChatCategory.PRIVATE, body);
        }
        if (!signedMessage) {
            // Some servers send their own formatted lines through profileless chat.
            var parsed = ChatLine.fromGame(body);
            if (parsed.category() != ChatCategory.SERVER || !type.is(ChatType.CHAT)) return parsed;
        }
        return new ChatLine(ChatCategory.PUBLIC, body);
    }

    static String content(Component displayed, ChatTypeDecoration decoration) {
        if (displayed.getContents() instanceof TranslatableContents translated
                && translated.getKey().equals(decoration.translationKey())) {
            int index = decoration.parameters().indexOf(ChatTypeDecoration.Parameter.CONTENT);
            Object[] args = translated.getArgs();
            if (index >= 0 && index < args.length && args[index] instanceof Component body) {
                return ChatLine.stripFormatting(body.getString());
            }
        }
        return ChatLine.stripFormatting(displayed.getString());
    }
}
