package dev.jeremydevv.exilesplus;

import com.mojang.blaze3d.platform.NativeImage;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import net.minecraft.resources.Identifier;

/** Draw a plus on recognized server textures without bundling their artwork. */
public final class ExilesLogo {
    private static final Identifier SIDEBAR = Identifier.fromNamespaceAndPath("minebounds", "hud/sidebar/exiles_logo.png");
    private static final Identifier SCOREBOARD = Identifier.fromNamespaceAndPath("minebounds", "gui/scoreboard/scoreboard_main.png");
    private static final Identifier BANNER = Identifier.fromNamespaceAndPath("minebounds", "gamemodes/exiles.png");

    // SHA-256 of row-major ARGB pixels, ignoring RGB in fully transparent pixels.
    private static final String SIDEBAR_HASH = "3753d689becd8abf464ad316adfda85c87649f69544b0249cc249c9c2c488591";
    private static final String SCOREBOARD_HASH = "b08ad56c813b151c55fff6af7597b6cb498bcf59a2c9354e9b32a34bf8c635fe";
    private static final String BANNER_HASH = "00f9ecded4a0c6062ed7475da6a700ed11760ce1d3aef51ff6d1e700ae2dee65";

    private ExilesLogo() { }

    public static NativeImage bitmap(Identifier file, NativeImage image) {
        return apply(file, image, true, SIDEBAR_HASH, SCOREBOARD_HASH, BANNER_HASH);
    }

    public static void texture(Identifier file, NativeImage image) {
        apply(file, image, false, SIDEBAR_HASH, SCOREBOARD_HASH, BANNER_HASH);
    }

    static NativeImage apply(Identifier file, NativeImage image, boolean bitmap,
            String sidebarHash, String scoreboardHash, String bannerHash) {
        if (image.format() != NativeImage.Format.RGBA) return image;
        if (file.equals(bitmap ? SIDEBAR : SIDEBAR.withPrefix("textures/"))
                && matches(image, 95, 23, sidebarHash)) {
            NativeImage mark = new NativeImage(108, 23, true);
            image.copyRect(mark, 0, 0, 0, 0, 95, 23, false, false);
            plus(mark, 101, 11, 5, 2);
            if (bitmap) {
                image.close();
                return mark;
            }
            // Standalone sidebar textures retain their original UVs.
            try (mark) {
                for (int y = 0; y < 23; y++) for (int x = 0; x < 95; x++) {
                    image.setPixel(x, y, mark.getPixel((x * 108 + 54) / 95, y));
                }
            }
        } else if (file.equals(bitmap ? SCOREBOARD : SCOREBOARD.withPrefix("textures/"))
                && matches(image, 109, 73, scoreboardHash)) {
            // Move the header left into the blank margin, leaving the panel untouched.
            for (int y = 0; y < 23; y++) for (int x = 1; x <= 95; x++) {
                image.setPixel(x, y, image.getPixel(x + 13, y));
            }
            image.fillRect(96, 0, 13, 23, 0);
            plus(image, 102, 11, 5, 2);
        } else if (file.equals(bitmap ? BANNER : BANNER.withPrefix("textures/"))
                && matches(image, 145, 104, bannerHash)) {
            plus(image, 132, 53, 8, 4);
        }
        return image;
    }

    private static boolean matches(NativeImage image, int width, int height, String expected) {
        return image.getWidth() == width && image.getHeight() == height && digest(image).equals(expected);
    }

    static String digest(NativeImage image) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (int pixel : image.getPixels()) {
                if (pixel >>> 24 == 0) pixel = 0;
                for (int shift = 24; shift >= 0; shift -= 8) hash.update((byte) (pixel >>> shift));
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void plus(NativeImage image, int centerX, int centerY, int radius, int arm) {
        for (int y = -radius; y <= radius; y++) for (int x = -radius; x <= radius; x++) {
            if (Math.abs(x) > arm && Math.abs(y) > arm) continue;
            int color = 0xffffd078;
            if (y == radius || (y == arm && Math.abs(x) > arm) || x == radius || (x == arm && Math.abs(y) > arm)) {
                color = 0xffb56318;
            } else if (y == -radius || (y == -arm && Math.abs(x) > arm) || x == -radius || (x == -arm && Math.abs(y) > arm)) {
                color = 0xfffff4bb;
            }
            image.setPixel(centerX + x, centerY + y, color);
        }
    }
}
