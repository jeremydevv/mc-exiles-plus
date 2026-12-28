package dev.jeremydevv.exilesplus.chat;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class BlockedAdHistory {
    private static final Identifier TOGGLE = Identifier.fromNamespaceAndPath("exiles_plus", "toggle_ad");
    private final IdentityHashMap<GuiMessage, Entry> entries = new IdentityHashMap<>();

    public void show(Component original, List<GuiMessage> messages, Consumer<Component> add) {
        // Only the clean placeholder reaches vanilla logging. A filtered message has no entry.
        Entry entry = new Entry(original);
        Component placeholder = entry.collapsed();
        add.accept(placeholder);
        if (!messages.isEmpty() && messages.getFirst().content() == placeholder) {
            entries.put(messages.getFirst(), entry);
        }
    }

    public static boolean isControl(ClickEvent click) {
        return click instanceof ClickEvent.Custom custom && TOGGLE.equals(custom.id());
    }

    public boolean toggle(ClickEvent click, List<GuiMessage> messages) {
        if (!isControl(click)) return false;
        for (int i = 0; i < messages.size(); i++) {
            GuiMessage message = messages.get(i);
            Entry entry = entries.get(message);
            // Only the exact local button object can toggle an ad, even for identical messages.
            if (entry == null || entry.button != click) continue;
            entries.remove(message);
            GuiMessage replacement = replace(message, entry.toggle());
            messages.set(i, replacement);
            entries.put(replacement, entry);
            return true;
        }
        return false;
    }

    public void prune(List<GuiMessage> messages) {
        if (entries.isEmpty()) return;
        var retained = new IdentityHashMap<GuiMessage, Entry>();
        for (GuiMessage message : messages) {
            Entry entry = entries.get(message);
            if (entry != null) retained.put(message, entry);
        }
        entries.clear();
        entries.putAll(retained);
    }

    public void clear() {
        entries.clear();
    }

    public boolean clear(List<GuiMessage> messages) {
        if (entries.isEmpty()) return false;
        messages.replaceAll(this::redact);
        clear();
        return true;
    }

    public List<GuiMessage> snapshot(List<GuiMessage> messages) {
        if (entries.isEmpty()) return messages;
        return messages.stream().map(this::redact).toList();
    }

    private GuiMessage redact(GuiMessage message) {
        return entries.containsKey(message)
                ? replace(message, Component.literal("AD blocked").withStyle(ChatFormatting.GRAY))
                : message;
    }

    private static GuiMessage replace(GuiMessage message, Component content) {
        return new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag());
    }

    private static final class Entry {
        private final Component original;
        private ClickEvent button;
        private boolean expanded;

        Entry(Component original) {
            this.original = original;
        }

        Component collapsed() {
            return Component.empty().append(Component.literal("AD blocked ").withStyle(ChatFormatting.GRAY))
                    .append(button("[Show]"));
        }

        Component toggle() {
            expanded = !expanded;
            if (!expanded) return collapsed();
            // Sibling controls must never inherit the original's style or click action.
            return Component.empty().append(original.copy()).append(" ").append(button("[Hide]"));
        }

        private Component button(String label) {
            button = new ClickEvent.Custom(TOGGLE, Optional.empty());
            return Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                    .withUnderlined(true).withClickEvent(button));
        }
    }
}
