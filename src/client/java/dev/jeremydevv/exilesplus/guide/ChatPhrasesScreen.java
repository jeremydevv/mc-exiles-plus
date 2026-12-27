package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.chat.ChatSettings;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class ChatPhrasesScreen extends MenuScreen {
    private final List<MenuButton> remove = new ArrayList<>();
    private List<String> phrases;
    private EditBox input;
    private Box field;
    private MenuButton add, previous, next;
    private int page, pages;

    ChatPhrasesScreen(Screen parent, GuideSession session) {
        super(parent, session, "Blocked phrases");
    }

    @Override void buildContent() {
        String draft = input == null ? "" : input.getValue();
        int left = layout.panel().x() + layout.gap(), top = layout.top() + layout.gap();
        field = new Box(left, top, layout.panel().w() - 65, 20);
        input = addRenderableWidget(new EditBox(font, left + 6, top + 6, field.w() - 12, 12,
                Component.literal("Word or phrase to block")));
        input.setBordered(false);
        input.setTextShadow(false);
        input.setTextColor(WHITE);
        input.setMaxLength(ChatSettings.MAX_PHRASE_LENGTH);
        input.setValue(draft);
        add = button(new Box(field.right() + 5, top, 50, 20), "Add phrase", this::addPhrase,
                (a, b, hot, active) -> a.action(b, null, "Add", hot, active, MINT));
        input.setResponder(value -> updateAdd());

        remove.clear();
        for (int i = 0; i < layout.capacity(); i++) {
            int index = i;
            remove.add(button(layout.row(i), "Remove phrase", () -> removePhrase(index),
                    (a, b, hot, active) -> {
                        a.tileSurface(b, hot);
                        a.text(a.fit(phrase(index), b.w() - 36), b.x() + 7, b.cy(), WHITE);
                        MenuIcon.CLOSE.draw(a, b.right() - 12, b.cy(), 1, hot ? CORAL : MUTED);
                    }));
        }
        previous = button(layout.previousPage(), "Previous page", () -> turn(-1),
                (a, b, hot, active) -> a.action(b, MenuIcon.PREVIOUS, "", hot, active, SILVER));
        next = button(layout.nextPage(), "Next page", () -> turn(1),
                (a, b, hot, active) -> a.action(b, MenuIcon.NEXT, "", hot, active, SILVER));
    }

    @Override protected void setInitialFocus() {
        setInitialFocus(input);
    }

    private String phrase(int index) {
        return phrases.get(page * remove.size() + index);
    }

    private void turn(int offset) {
        page = Math.clamp(page + offset, 0, pages - 1);
        updateContent();
    }

    private void updateAdd() {
        if (phrases == null) return;
        String value = input.getValue().strip();
        add.active = !value.isEmpty() && phrases.size() < ChatSettings.MAX_PHRASES
                && phrases.stream().noneMatch(value::equalsIgnoreCase);
    }

    private void addPhrase() {
        var values = new ArrayList<>(phrases);
        values.add(input.getValue().strip());
        session.chatPreferences().change(c -> c.withPhrases(values));
        page = (values.size() - 1) / remove.size();
        refresh();
        if (phrases.equals(values)) input.setValue("");
        setInitialFocus(input);
    }

    private void removePhrase(int index) {
        var values = new ArrayList<>(phrases);
        values.remove(page * remove.size() + index);
        session.chatPreferences().change(c -> c.withPhrases(values));
        refresh();
        if (phrases.isEmpty()) setInitialFocus(input);
        else setInitialFocus(remove.get(Math.min(index, phrases.size() - page * remove.size() - 1)));
    }

    @Override void updateContent() {
        phrases = session.chatPreferences().get().phrases();
        pages = Math.max(1, Math.ceilDiv(phrases.size(), remove.size()));
        page = Math.min(page, pages - 1);
        previous.active = page > 0;
        next.active = page + 1 < pages;
        updateAdd();
        for (int i = 0; i < remove.size(); i++) {
            var row = remove.get(i);
            boolean shown = page * remove.size() + i < phrases.size();
            row.setVisible(shown);
            if (shown) row.describe("Remove " + phrase(i), phrase(i));
        }
    }

    @Override void drawContent(MenuArt a) {
        a.rect(field, DARK);
        if (input.getValue().isEmpty()) a.text("Word or phrase", field.x() + 6, field.cy(), MUTED);
        if (phrases.isEmpty()) {
            a.centered("Block words in public and direct chat", layout.panel().cx(), layout.row(1).cy(), SILVER);
            a.centered("Matches ignore capitalization", layout.panel().cx(), layout.row(2).cy(), MUTED);
        }
        int left = layout.previousPage().right();
        int right = layout.nextPage().x() - layout.gap();
        int y = layout.previousPage().cy();
        a.centered((page + 1) + " / " + pages, left + 30, y, WHITE);
        String status = session.chatPreferences().problem() ? "Check chat.json"
                : phrases.size() == ChatSettings.MAX_PHRASES ? "Limit reached"
                : !input.getValue().isBlank() && !add.active ? "Already blocked"
                : phrases.isEmpty() ? "" : "Select a phrase to remove it";
        a.right(a.fit(status, right - left - 65), right, y, MUTED);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (input.isFocused() && event.isConfirmation() && add.active) {
            addPhrase();
            return true;
        }
        return super.keyPressed(event);
    }
}
