package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class ForgeTrailExtraction {
    @Shadow private ClientLevel level;
    @Shadow @Final private LevelRenderState levelRenderState;

    @Inject(method = "extract", at = @At("RETURN"))
    private void exilesPlus$extract(DeltaTracker delta, Camera camera, float ticks, CallbackInfo ci) {
        var guide = GuideClient.renderer();
        if (guide != null) guide.extract(level, levelRenderState, delta.getGameTimeDeltaPartialTick(false));
    }
}
