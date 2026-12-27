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

/** The full survey and a single high-resolution HUD tile. Minecraft owns both GPU handles. */
public final class MapTexture extends TextureProvider2d {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("exiles_plus", "world_ground");
    private static final TextureMetadataSection SAMPLING = new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0);
    private static final Identifier DETAIL = Identifier.fromNamespaceAndPath("exiles_plus", "minimap_detail");
    private static final MapDetail cache = new MapDetail();
    private static TextureManager owner, detailOwner;
    private static MapGround uploaded;
    private static MapDetail.Tile detail;

    private final int width, height;
    private final byte[] pixels;

    private MapTexture(int width, int height, byte[] pixels) {
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    private static void bind(Minecraft client, MapGround ground) {
        var textures = client.getTextureManager();
        if (owner != textures || uploaded != ground) {
            // Re-registering the same ID disposes of the previous handle, including after a hot reload.
            textures.registerProvider(ID, new MapTexture(ground.grid.columns(), ground.grid.rows(), ground.pixels));
            owner = textures;
            uploaded = ground;
        }
    }

    static void inset(Minecraft client, GuiGraphicsExtractor g, MapGround ground, MapViewport view,
                      int x, int y, int size) {
        viewport(client, g, ground, view, x, y, size, size);
    }

    private static void viewport(Minecraft client, GuiGraphicsExtractor g, MapGround ground, MapViewport view,
                                 int x, int y, int width, int height) {
        double x0 = view.worldX(0), z0 = view.worldZ(0), x1 = view.worldX(width), z1 = view.worldZ(height);
        var tile = Math.max(x1 - x0, z1 - z0) <= 320.01 ? cache.lookup(ground, x0, z0, x1, z1) : null;
        if (tile != null) {
            var textures = client.getTextureManager();
            if (detail != tile || detailOwner != textures) {
                textures.registerProvider(DETAIL, new MapTexture(tile.width(), tile.height(), tile.rgba()));
                detail = tile;
                detailOwner = textures;
            }
            g.blit(DETAIL, x, y, x + width, y + height,
                    (float)((x0 - tile.x()) / tile.metresWide()), (float)((x1 - tile.x()) / tile.metresWide()),
                    (float)((z0 - tile.z()) / tile.metresHigh()), (float)((z1 - tile.z()) / tile.metresHigh()));
            if (width == height && width <= 104) MapBrowser.notify(MapBrowser.Event.DETAIL);
            return;
        }
        bind(client, ground);
        var grid = ground.grid;
        double dx = grid.columns() * MapGround.CELL, dz = grid.rows() * MapGround.CELL;
        g.blit(ID, x, y, x + width, y + height,
                (float)((x0 - grid.x()) / dx), (float)((x1 - grid.x()) / dx),
                (float)((z0 - grid.z()) / dz), (float)((z1 - grid.z()) / dz));
    }

    static void draw(Minecraft client, GuiGraphicsExtractor graphics, MapGround ground, MapViewport view) {
        viewport(client, graphics, ground, view, 0, 0, graphics.guiWidth(), graphics.guiHeight());
    }

    /** Call on the client thread before unloading the guide. Ordinary screen closes keep the map warm. */
    public static void release(Minecraft client) {
        cache.clear();
        if (detailOwner != null && detailOwner == client.getTextureManager()) {
            detailOwner.release(DETAIL);
            detailOwner = null;
            detail = null;
        }
        if (owner != null && owner == client.getTextureManager()) {
            owner.release(ID);
            owner = null;
            uploaded = null;
        }
    }

    @Override public TextureContents prepareState(ResourceManager resources, Identifier id) {
        var image = new NativeImage(width, height, false);
        try {
            MemoryUtil.memByteBuffer(image.getPointer(), pixels.length).put(pixels);
            return new TextureContents(image, SAMPLING);
        } catch (RuntimeException | Error failure) {
            image.close();
            throw failure;
        }
    }
}
