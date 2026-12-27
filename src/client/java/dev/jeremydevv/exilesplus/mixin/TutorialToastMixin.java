package dev.jeremydevv.exilesplus.mixin;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide vanilla tutorial pop-ups without changing saved tutorial progress or other toasts. */
@Mixin(ToastManager.class)
abstract class TutorialToastMixin {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$hideTutorial(Toast toast, CallbackInfo ci) {
        if (toast instanceof TutorialToast) ci.cancel();
    }
}
