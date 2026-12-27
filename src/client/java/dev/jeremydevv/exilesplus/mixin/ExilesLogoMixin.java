package dev.jeremydevv.exilesplus.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jeremydevv.exilesplus.ExilesLogo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Fit the wider sidebar glyph only when we actually added the plus. */
@Mixin(targets = "net.minecraft.client.gui.font.providers.BitmapProvider$Definition")
abstract class ExilesLogoMixin {
    @Shadow @Final private Identifier file;

    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage exilesPlus$glyph(NativeImage image, ResourceManager resources,
            @Share("expanded") LocalBooleanRef expanded) {
        NativeImage glyph = ExilesLogo.bitmap(file, image);
        expanded.set(glyph != image);
        return glyph;
    }

    @ModifyExpressionValue(method = "load", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/font/providers/BitmapProvider$Definition;height:I"))
    private int exilesPlus$fit(int height, @Share("expanded") LocalBooleanRef expanded) {
        return expanded.get() && height == 23 ? 20 : height;
    }
}
