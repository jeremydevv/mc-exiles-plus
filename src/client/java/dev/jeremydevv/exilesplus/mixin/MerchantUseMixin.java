package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.MerchantUse;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MerchantUseMixin {
    // Keep the vanilla use cooldown and stop before either hand can send an interaction.
    @Inject(method = "startUseItem", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I", opcode = Opcodes.PUTFIELD,
            shift = At.Shift.AFTER), cancellable = true)
    private void exilesPlus$confirmMerchant(CallbackInfo ci) {
        if (MerchantUse.block(Minecraft.getInstance())) ci.cancel();
    }
}
