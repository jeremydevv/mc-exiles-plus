package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.chat.ChatCategory;
import dev.jeremydevv.exilesplus.chat.ChatSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class ChatSettingsScreen extends MenuScreen {
    private record Switch(MenuButton button, String label, String description, Predicate<ChatSettings> enabled) {}

    private final List<Switch> switches = new ArrayList<>();
    private ChatSettings chat;
    private MenuButton phrases;

    ChatSettingsScreen(Screen parent, GuideSession session) {
        super(parent, session, "Chat");
    }

    @Override MenuLayout menuLayout() {
        return MenuLayout.chat(width, height);
    }

    @Override void buildContent() {
        switches.clear();
        var categories = ChatCategory.values();
        int rows = Math.ceilDiv(categories.length + 1, 2) + 1;
        for (var category : categories) {
            String description = switch (category) {
                case PUBLIC -> "Show messages in public player chat.";
                case PRIVATE -> "Show direct messages and private team chat.";
                case PROGRESS -> "Show level, rank and prestige announcements.";
                case STORE -> "Show MineBounds store purchase broadcasts.";
                case SERVER -> "Show other server messages, including command replies and teleport requests.";
            };
            addSwitch(rows, category.label(), "", description, c -> c.visible(category), c -> c.toggle(category));
        }
        addSwitch(rows, "Mute ads", "Public chat", "Hide likely player ads such as /pwarp shop pitches, trades and stream promotions.",
                ChatSettings::muteAds, ChatSettings::toggleAds);

        int footer = (rows - 1) * 2;
        phrases = button(layout.tile(footer, 2, rows), "Blocked phrases",
                () -> minecraft.gui.setScreen(new ChatPhrasesScreen(this, session)),
                (a, b, hot, active) -> a.feature(b, MenuIcon.SEARCH, GOLD,
                        "Phrases (" + chat.phrases().size() + ")", "Public and direct", End.OPEN, "", hot, active));
        button(layout.tile(footer + 1, 2, rows), "Chat display",
                () -> minecraft.gui.setScreen(new ChatOptionsScreen(this, minecraft.options)),
                (a, b, hot, active) -> a.feature(b, MenuIcon.DISPLAY, BLUE, "Chat display",
                        "All servers", End.OPEN, "", hot, active))
                .describe("Chat display", "Change Minecraft's chat scale, width, height and opacity for all servers.");
    }

    private void addSwitch(int rows, String label, String scope, String description, Predicate<ChatSettings> enabled,
                           UnaryOperator<ChatSettings> operation) {
        var widget = button(layout.tile(switches.size(), 2, rows), label, () -> {
            session.chatPreferences().change(operation);
            refresh();
        }, (a, b, hot, active) -> {
            a.tileSurface(b, hot);
            boolean ads = !scope.isEmpty();
            a.text(a.fit(label, b.w() - 42), b.x() + 8, b.cy() - (ads ? 6 : 0), WHITE);
            if (ads) a.text(scope, b.x() + 8, b.cy() + 6, MUTED);
            a.toggle(b.right() - 17, b.cy(), enabled.test(chat), hot);
        });
        switches.add(new Switch(widget, label, description, enabled));
    }

    @Override void updateContent() {
        chat = session.chatPreferences().get();
        for (var item : switches) {
            item.button.describe(item.label + (item.enabled.test(chat) ? " on" : " off"), item.description);
        }
        phrases.describe("Blocked phrases: " + chat.phrases().size(), null);
    }

    @Override void drawContent(MenuArt art) {
        if (session.chatPreferences().problem()) {
            art.centered("Couldn’t read or save chat.json", layout.panel().cx(), layout.bottom() + 9, CORAL);
        }
    }
}
