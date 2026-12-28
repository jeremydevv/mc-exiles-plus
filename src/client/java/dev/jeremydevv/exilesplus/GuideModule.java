package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.poi.PoiRepository;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Fabric owns one set of event listeners for the whole client lifetime. */
public interface GuideModule {
    PoiRepository.Source source();
    Screen screen(Screen parent);
    void tick(Minecraft client);
    void hud(GuiGraphicsExtractor graphics);
    default void pickaxeUpgrades(GuiGraphicsExtractor graphics) {}
    boolean dismissTurbo(Minecraft client);
    void extract(ClientLevel level, LevelRenderState state, float partialTick);
    void submit(LevelRenderState state, PoseStack stack, SubmitNodeCollector collector);
    String status();
}
