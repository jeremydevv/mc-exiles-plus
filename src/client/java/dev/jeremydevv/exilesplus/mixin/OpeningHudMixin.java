package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.opening.LootOpenings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class OpeningHudMixin {
    // Hide the gameplay HUD for this overlay only. Chat still receives and stores messages.
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$openingHud(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.overlay() instanceof LootOpenings) ci.cancel();
    }
}
