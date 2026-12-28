package dev.jeremydevv.exilesplus.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jeremydevv.exilesplus.GuideClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class ForgeTrailSubmission {
    @Inject(method = "submitFeatures", at = @At("RETURN"))
    private void exilesPlus$submit(LevelRenderState state, SubmitNodeCollector collector, boolean outline, CallbackInfo ci) {
        var guide = GuideClient.renderer();
        if (guide != null) guide.submit(state, new PoseStack(), collector);
    }
}
