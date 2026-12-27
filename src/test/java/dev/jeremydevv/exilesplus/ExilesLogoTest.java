package dev.jeremydevv.exilesplus;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExilesLogoTest {
    private static final Identifier SIDEBAR = Identifier.parse("minebounds:hud/sidebar/exiles_logo.png");
    private static final Identifier BANNER = Identifier.parse("minebounds:gamemodes/exiles.png");
    private static final Identifier SCOREBOARD = Identifier.parse("minebounds:gui/scoreboard/scoreboard_main.png");

    private NativeImage apply(Identifier id, NativeImage image, boolean bitmap, String hash) {
        return ExilesLogo.apply(bitmap ? id : id.withPrefix("textures/"), image, bitmap, hash, hash, hash);
    }

    @Test void sidebarBitmapExpandsOnlyOnce() {
        var source = new NativeImage(95, 23, true);
        source.setPixel(17, 4, 0xff224466);
        String hash = ExilesLogo.digest(source);
        try (var glyph = apply(SIDEBAR, source, true, hash)) {
            assertEquals(108, glyph.getWidth());
            assertEquals(23, glyph.getHeight());
            assertEquals(0xff224466, glyph.getPixel(17, 4));
            assertEquals(0xffffd078, glyph.getPixel(101, 11));
            assertSame(glyph, apply(SIDEBAR, glyph, true, hash));
        }
    }

    @Test void directSidebarPreservesUvDimensions() {
        try (var image = new NativeImage(95, 23, true)) {
            String hash = ExilesLogo.digest(image);
            assertSame(image, apply(SIDEBAR, image, false, hash));
            assertEquals(95, image.getWidth());
            assertEquals(23, image.getHeight());
            assertEquals(0xffffd078, image.getPixel(89, 11));
            int[] after = image.getPixels();
            apply(SIDEBAR, image, false, hash);
            assertArrayEquals(after, image.getPixels());
        }
    }

    @Test void panelAndBannerMatchAcrossLoadPaths() {
        for (boolean bitmap : new boolean[]{true, false}) {
            try (var panel = new NativeImage(109, 73, true); var banner = new NativeImage(145, 104, true)) {
                panel.setPixel(14, 7, 0xff223344);
                panel.fillRect(0, 23, 109, 50, 0xff112233);
                String panelHash = ExilesLogo.digest(panel);
                apply(SCOREBOARD, panel, bitmap, panelHash);
                assertEquals(0xff223344, panel.getPixel(1, 7));
                assertEquals(0xffffd078, panel.getPixel(102, 11));
                for (int y = 23; y < 73; y++) for (int x = 0; x < 109; x++) {
                    assertEquals(0xff112233, panel.getPixel(x, y));
                }
                int[] after = panel.getPixels();
                apply(SCOREBOARD, panel, bitmap, panelHash);
                assertArrayEquals(after, panel.getPixels());

                banner.setPixel(142, 8, 0xff778899);
                String bannerHash = ExilesLogo.digest(banner);
                apply(BANNER, banner, bitmap, bannerHash);
                assertEquals(0xff778899, banner.getPixel(142, 8));
                assertEquals(0xffffd078, banner.getPixel(132, 53));
                assertEquals(0, banner.getPixel(124, 45));
                after = banner.getPixels();
                apply(BANNER, banner, bitmap, bannerHash);
                assertArrayEquals(after, banner.getPixels());
            }
        }
    }

    @Test void unknownArtworkAndDimensionsRemainUntouched() {
        try (var image = new NativeImage(95, 23, true); var resized = new NativeImage(96, 23, true)) {
            String hash = ExilesLogo.digest(image);
            image.setPixel(1, 1, 0xffabcdef);
            int[] before = image.getPixels();
            assertSame(image, apply(SIDEBAR, image, true, hash));
            ExilesLogo.texture(SIDEBAR.withPrefix("textures/"), image);
            assertSame(image, apply(Identifier.parse("other:hud/sidebar/exiles_logo.png"), image, true,
                    ExilesLogo.digest(image)));
            assertArrayEquals(before, image.getPixels());
            assertSame(resized, apply(SIDEBAR, resized, true, ExilesLogo.digest(resized)));
            assertArrayEquals(new int[96 * 23], resized.getPixels());
        }
    }
}
