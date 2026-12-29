package dev.jeremydevv.exilesplus.items;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemTextTest {
    @Test void shortDescriptionsStayCompleteAndLongOnesLeaveRoomForMore() {
        assertEquals(List.of(), ItemText.preview("", 18, String::length));
        assertEquals(List.of("Short description"), ItemText.preview(" Short   description ", 18, String::length));
        assertEquals(List.of("Five small words", "fit two lines"), ItemText.preview("Five small words fit two lines", 16, String::length));
        var longPreview = ItemText.preview("Look for this ore in the deepest levels of the mine.", 18, String::length);
        assertEquals(2, longPreview.size());
        assertTrue(ItemText.truncated(longPreview));
        assertTrue(longPreview.stream().allMatch(line -> line.length() <= 18));
        assertEquals("Look for this ore", longPreview.getFirst());
    }
}
