package dev.jeremydevv.exilesplus.browser;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.system.MemoryUtil;

/** A single cached player marker for the world map and minimap. Minecraft yaw 0 faces south. */
final class MapCompass extends TextureProvider2d {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("exiles_plus", "navigator");
    private static TextureManager owner;

    static void draw(GuiGraphicsExtractor g, int x, int y, float angle, int radius) {
        var textures = Minecraft.getInstance().getTextureManager();
        if (owner != textures) {
            textures.registerProvider(ID, new MapCompass());
            owner = textures;
        }
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y).rotate((float)Math.toRadians(angle));
            g.blit(ID, -radius, -radius, radius, radius, 0f, 1f, 0f, 1f);
        } finally { pose.popMatrix(); }
    }

    static void release() {
        if (owner != null) owner.release(ID);
        owner = null;
    }

    static int color(double x, double y) {
        double distance = x * x + y * y;
        if (distance > 256) return 0;
        if (distance > 203) return 0xff10212c;
        if (distance > 145) return 0xfff4ffff;
        if (y > 10 || y < -5.5 - Math.abs(x) * .36 || Math.abs(x) > (10 - y) * .51) return 0xff0a3751;
        return x < 0 ? 0xffb4f8ff : 0xff22daff;
    }

    @Override public TextureContents prepareState(ResourceManager resources, Identifier id) {
        var image = new NativeImage(32,32,false);
        try {
            var pixels = MemoryUtil.memByteBuffer(image.getPointer(), 32 * 32 * 4);
            for (int y=0; y<32; y++) for (int x=0; x<32; x++) {
                int p = color(x - 15.5, y - 15.5);
                pixels.put((byte)(p >> 16)).put((byte)(p >> 8)).put((byte)p).put((byte)(p >>> 24));
            }
            return new TextureContents(image, new TextureMetadataSection(true, true, MipmapStrategy.CUTOUT, 0));
        } catch (RuntimeException | Error failure) {
            image.close();
            throw failure;
        }
    }
}
