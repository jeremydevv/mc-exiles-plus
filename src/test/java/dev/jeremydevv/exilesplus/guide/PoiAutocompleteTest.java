package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PoiAutocompleteTest {
    private final PoiCatalog catalog = new PoiCatalog(List.of(
            new WikiPoi("waystone:k", "Kindled Roots", "mines", "k", 5, 74, 0, "Mine K", ""),
            new WikiPoi("npc:1", "Carl", "npc", "npc", 1, 76, 0, "Shop", ""),
            new WikiPoi("npc:2", "Carla", "npc", "npc", 4, 76, 0, "Shop", ""),
            new WikiPoi("npc:3", "Carlos", "npc", "npc", 7, 76, 0, "Shop", "")));
    private final PoiAutocomplete bar = new PoiAutocomplete();
    private EditBox field;
    private PoiSearch.Results matches;
    private static final int X = 48, Y = 30, WIDTH = 218;

    private void open(String query, boolean inline) {
        // Exercise the real edit responder without requesting input focus from a game window.
        var font = new Font(null) {
            @Override public int width(String text) { return text.length() * 6; }
            @Override public String plainSubstrByWidth(String text, int n, boolean reverse) {
                return text.substring(0, Math.clamp(n / 6, 0, text.length()));
            }
            @Override public String plainSubstrByWidth(String text, int n) {
                return plainSubstrByWidth(text, n, false);
            }
        };
        field = new EditBox(font, X, 8, WIDTH - 31, 12, Component.literal("Search")) {
            @Override public boolean isFocused() { return true; }
        };
        field.setBordered(false);
        bar.bind(field, font, X, Y, WIDTH, 107, inline, () -> matches = bar.update(catalog, null));
        field.setValue(query);
    }

    private static MouseButtonEvent click(int x, int y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    private static KeyEvent key(int code) { return new KeyEvent(code, code, 0, false); }

    @Test void mineCompletionAcceptsSpacesAndDoesNotSubmitATrail() {
        open("k mine", false);
        assertFalse(bar.key(key(InputConstants.KEY_SPACE), true));
        assertTrue(bar.key(key(InputConstants.KEY_TAB), true));
        assertEquals("Mine K", field.getValue());
        assertFalse(bar.open());
        assertEquals("Kindled Roots", matches.top().name());
        assertFalse(bar.key(key(InputConstants.KEY_RETURN), true));
        bar.clear();
        assertNull(matches.top());
        assertEquals("", field.getValue());
    }

    @Test void smallMapShowsTwoChoicesClearOfThePinAndConsumesSecondaryClicks() {
        open("car", false);
        assertTrue(bar.open());
        assertTrue(Y + bar.height() <= 107);
        assertFalse(bar.contains(160, 120));
        assertFalse(bar.click(click(X - 1, Y, InputConstants.MOUSE_BUTTON_LEFT)));
        assertTrue(bar.click(click(X + 10, Y + 20, InputConstants.MOUSE_BUTTON_RIGHT)));
        assertEquals("car", field.getValue());
        assertTrue(bar.click(click(X + 10, Y + 43, InputConstants.MOUSE_BUTTON_LEFT)));
        assertEquals("Carla", field.getValue());
        assertFalse(bar.open());
        assertEquals(1, matches.choices.size());
    }

    @Test void inlineArrowsAndWheelMoveThroughAllChoicesAndEscapeLeavesText() {
        open("car", true);
        assertTrue(bar.click(click(X + WIDTH - 4, Y + 30, InputConstants.MOUSE_BUTTON_LEFT)));
        assertTrue(bar.scroll(X + 3, Y + 25, -1));
        assertTrue(bar.key(key(InputConstants.KEY_TAB), false));
        assertEquals("Carlos", field.getValue());
        field.setValue("car");
        assertTrue(bar.key(key(InputConstants.KEY_UP), false));
        assertTrue(bar.key(key(InputConstants.KEY_ESCAPE), false));
        assertFalse(bar.open());
        assertEquals("car", field.getValue());
    }

    @Test void typeTabsRestrictAndRestoreTheSameTextAtThePaintedBoundary() {
        open("car", false);
        assertTrue(bar.click(click(X + 2 * WIDTH / 5, Y + 4, InputConstants.MOUSE_BUTTON_LEFT)));
        assertEquals("mob: car", bar.value());
        assertNull(matches.top());
        assertTrue(bar.click(click(X + 5, Y + 4, InputConstants.MOUSE_BUTTON_LEFT)));
        assertEquals("car", bar.value());
        assertEquals(3, matches.choices.size());
        assertTrue(bar.key(key(InputConstants.KEY_DOWN), false));
        assertTrue(bar.key(key(InputConstants.KEY_RETURN), false));
        assertEquals("Carla", field.getValue());
    }
}
