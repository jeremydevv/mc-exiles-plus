package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.poi.PoiRepository;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Fabric owns one set of event listeners for the whole client lifetime. */
public interface GuideModule {
    PoiRepository.Source source();
    Screen screen(Screen parent);
    void tick(Minecraft client);
    void hud(GuiGraphicsExtractor graphics);
    boolean dismissTurbo(Minecraft client);
    void extract(LevelExtractionContext context);
    void submit(LevelSubmitContext context);
    String status();
}
