package dev.jeremydevv.exilesplus;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GuideSessionTest {
    @Test void serverMatchIsExact() {
        assertTrue(GuideSession.accepts("play.minebounds.com"));
        assertTrue(GuideSession.accepts("PLAY.MINEBOUNDS.COM.:25565"));
        assertTrue(GuideSession.accepts("minebounds.com"));
        assertFalse(GuideSession.accepts(null));
        assertFalse(GuideSession.accepts("play.minebounds.com.example.net"));
        assertFalse(GuideSession.accepts("unrelated-minebounds.com"));
    }
}
