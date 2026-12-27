package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMouse;

/** Sample at HUD frequency so short presses between ticks still work. Apply on the client tick. */
final class WaypointInput {
    private boolean down;
    private String pending;

    void sample(Minecraft client, WikiPoi aimed, boolean combat) {
        if (combat || !client.isWindowActive() || !client.mouseHandler.isMouseGrabbed()) {
            cancel();
            return;
        }
        boolean pressed = (SDLMouse.nSDL_GetMouseState(0L, 0L) & SDLMouse.SDL_BUTTON_MMASK) != 0;
        press(pressed, aimed);
    }

    void press(boolean pressed, WikiPoi aimed) {
        if (pressed && !down && aimed != null) pending = aimed.id();
        down = pressed;
    }

    void cancel() {
        pending = null;
        down = true;
    }

    String take() {
        String id = pending;
        pending = null;
        return id;
    }

    void tick(Minecraft client, GuideSession session, boolean combat) {
        if (combat || client.gui.screen() != null || client.gui.hud.isHidden() || !client.isWindowActive()
                || !client.mouseHandler.isMouseGrabbed() || !session.settings().markers()) {
            cancel();
            return;
        }
        String id = take();
        if (id != null) GuideActions.toggle(session, session.repository().view().catalog().get(id));
    }
}
