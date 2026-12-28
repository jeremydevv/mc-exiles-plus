package dev.jeremydevv.exilesplus;

import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

class GuideSessionTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void customInstanceKeepsGameplayHudButCannotUseOverworldNavigation() {
        var instance = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("minecraft", "instance"));
        assertTrue(GuideSession.supportsHud(true, true, instance));
        assertFalse(GuideSession.supportsNavigation(instance));
        assertTrue(GuideSession.supportsHud(true, true, Level.OVERWORLD));
        assertTrue(GuideSession.supportsNavigation(Level.OVERWORLD));
        assertFalse(GuideSession.supportsHud(false, true, instance));
        assertFalse(GuideSession.supportsHud(true, false, instance));
        assertFalse(GuideSession.supportsHud(true, true, null));
    }

    @Test void serverMatchIsExact() {
        assertTrue(GuideSession.accepts("play.minebounds.com"));
        assertTrue(GuideSession.accepts("PLAY.MINEBOUNDS.COM.:25565"));
        assertTrue(GuideSession.accepts("minebounds.com"));
        assertFalse(GuideSession.accepts(null));
        assertFalse(GuideSession.accepts("play.minebounds.com.example.net"));
        assertFalse(GuideSession.accepts("unrelated-minebounds.com"));
    }
}
