package dev.jeremydevv.exilesplus.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jeremydevv.exilesplus.ExilesLogo;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Standalone GUI textures, including the logo embedded in the scoreboard header. */
@Mixin(TextureContents.class)
abstract class ExilesLogoTextureMixin {
    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"))
    private static NativeImage exilesPlus$texture(NativeImage image, ResourceProvider resources, Identifier id) {
        ExilesLogo.texture(id, image);
        return image;
    }
}
