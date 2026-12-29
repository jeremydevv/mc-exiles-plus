package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.system.MemoryUtil;
import static dev.jeremydevv.exilesplus.guide.Portraits.*;

/** Nearest-neighbor sprite sheet for the field guide. Vanilla ore previews use the player's own item renderer. */
public final class PoiImages extends TextureProvider2d {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("exiles_plus", "guide_portraits");
    private static final TextureMetadataSection PIXEL = new TextureMetadataSection(false, true, MipmapStrategy.CUTOUT, 0);
    private static final Map<String,ItemStack> ITEMS = new HashMap<>();
    private static TextureManager owner;

    public static boolean drawPortrait(GuiGraphicsExtractor g, String name, int x, int y) {
        if (index(name) == 0) return false;
        draw(g, name, false, x, y + TILE / 2);
        return true;
    }

    static void draw(GuiGraphicsExtractor g, String name, boolean block, int x, int cy) {
        int cell = index(name);
        if (block && cell == 0 && item(g, name, x, cy)) return;
        var textures = Minecraft.getInstance().getTextureManager();
        if (owner != textures) {
            textures.registerProvider(ID, new PoiImages());
            owner = textures;
        }
        int size = block ? 12 : TILE;
        int u = cell % (WIDTH / TILE) * TILE, v = cell / (WIDTH / TILE) * TILE;
        g.blit(ID, x, cy - size / 2, x + size, cy + size / 2, u / (float) WIDTH, (u + TILE) / (float) WIDTH,
                v / (float) HEIGHT, (v + TILE) / (float) HEIGHT);
    }

    static boolean item(GuiGraphicsExtractor g, String name, int x, int cy) {
        if (!MenuArt.hasWorld()) return false;
        if (ITEMS.size() > 768) ITEMS.clear();
        ItemStack stack = ITEMS.computeIfAbsent(name, PoiImages::stack);
        if (stack.isEmpty()) return false;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, cy - 6).scale(.75f);
            g.fakeItem(stack, 0, 0);
        } finally { pose.popMatrix(); }
        return true;
    }

    static ItemStack stack(String name) {
        String key = name.toLowerCase(Locale.ROOT).replace(' ', '_');
        Identifier id = Identifier.tryBuild("minecraft", key);
        if (id == null || key.indexOf('/') >= 0) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    static void release() {
        if (owner != null) owner.release(ID);
        owner = null;
        ITEMS.clear();
    }

    @Override public TextureContents prepareState(ResourceManager resources, Identifier id) {
        NativeImage image = new NativeImage(WIDTH, HEIGHT, false);
        try {
            var out = MemoryUtil.memByteBuffer(image.getPointer(), WIDTH * HEIGHT * 4);
            for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) {
                int p = argb(x, y);
                out.put((byte)(p >> 16)).put((byte)(p >> 8)).put((byte)p).put((byte)(p >>> 24));
            }
            return new TextureContents(image, PIXEL);
        } catch (RuntimeException | Error failure) {
            image.close();
            throw failure;
        }
    }
}
