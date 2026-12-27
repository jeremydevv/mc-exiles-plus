package dev.jeremydevv.exilesplus.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.opening.LootOpenings;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class OpeningKeysMixin {
    // The reward container may still be open. No key should act on its invisible slots.
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$openingKey(long window, int action, KeyEvent event, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (!(client.gui.overlay() instanceof LootOpenings opening) || window != client.getWindow().handle()) return;
        if (action == InputConstants.PRESS && !event.repeat() && event.isEscape()) opening.skip();
        if (!client.options.keyScreenshot.matches(event) && !client.options.keyFullscreen.matches(event)) ci.cancel();
    }
}
