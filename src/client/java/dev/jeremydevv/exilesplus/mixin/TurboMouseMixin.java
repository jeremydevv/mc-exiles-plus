package dev.jeremydevv.exilesplus.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class TurboMouseMixin {
    @Shadow @Final private Minecraft minecraft;

    // After vanilla window and GUI handling, before this press can also use an item.
    @Inject(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;set(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)V"),
            cancellable = true)
    private void exilesPlus$dismissTurbo(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        if (action == InputConstants.PRESS && button.isRightMouse() && GuideClient.dismissTurbo(minecraft)) ci.cancel();
    }
}
