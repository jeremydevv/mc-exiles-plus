package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideModule;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.guide.combat.AttackWarning;
import dev.jeremydevv.exilesplus.mixin.BossHealthOverlayAccess;
import dev.jeremydevv.exilesplus.navigation.WalkingGuide;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.poi.WikiMapData;
import java.util.ArrayList;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.effect.MobEffects;

public class PoiGuide implements GuideModule {
    private static final Identifier ATTACK_VIGNETTE = Identifier.fromNamespaceAndPath("exiles_plus", "attack_warning");
    private final AttackWarning attackWarning = new AttackWarning();
    private TurboCharge turbo;
    private final ArrayList<Component> bossNames = new ArrayList<>();
    final GuideSession session;
    private final WaypointHud hud = new WaypointHud();
    private final CollectibleWaypoint collectible = new CollectibleWaypoint();
    private final MinimapKey menuKey = new MinimapKey();
    private final WaypointInput input = new WaypointInput();
    final TrailRenderer trail = new TrailRenderer();
    private ClientLevel level;
    private LocalPlayer turboPlayer;
    WalkingGuide route;
    StylePreferences styles;

    public PoiGuide(GuideSession session) { this.session = session; }

    @Override public PoiRepository.Source source() { return WikiMapData::fetch; }
    @Override public Screen screen(Screen parent) { return new ExilesMenuScreen(parent, session, styles); }

    @Override public void tick(Minecraft client) {
        if (styles == null) {
            styles = new StylePreferences(client.gameDirectory.toPath());
            turbo = new TurboCharge(session.miningPress());
        }
        styles.tick();
        attackWarning.tick(client, session.hudActive(client) && styles.get().attackWarning());
        if (session.active() || client.gui.screen() instanceof MenuScreen || MapBrowser.isMap(client.gui.screen())) {
            MapBrowser.update(client, session);
            WikiTables.tick(client.gameDirectory.toPath(), session.repository().view().catalog());
        }
        boolean changedWorld = session.level() != level;
        switch (menuKey.tick(client, session.active(), changedWorld)) {
            case MENU -> client.gui.setScreen(screen(null));
            case MAP -> MapBrowser.open(null, session);
            case NONE -> { }
        }
        if (changedWorld) {
            if (route != null) route.clear();
            if (level != null && session.level() == null) {
                MapBrowser.disconnect(client);
                PoiImages.release();
            }
            level = session.level();
            route = level == null ? null : new WalkingGuide(level);
            hud.clear();
            collectible.clear();
            input.cancel();
        }
        updateTurbo(client);
        if (level == null) return;
        input.tick(client, session, session.combatSeconds() > 0);
        var settings = session.settings();
        var player = client.player;
        route.survey(MapBrowser.survey());
        route.catalog(session.repository().view().catalog());
        route.sprintAvailable((player.getFoodData().getFoodLevel() > 6 || player.getAbilities().mayfly)
                && !player.isShiftKeyDown() && !player.isUsingItem() && !player.isPassenger()
                && !player.hasEffect(MobEffects.SLOWNESS)
                && !player.hasEffect(MobEffects.JUMP_BOOST) && !player.hasEffect(MobEffects.LEVITATION)
                && !player.hasEffect(MobEffects.SLOW_FALLING) && !player.hasEffect(MobEffects.BLINDNESS));
        route.tick(settings.trail() ? session.destination() : null, player.getX(), player.getY(), player.getZ(),
                player.onGround() || player.onClimbable(), player.isInWater());
        var destination = GuideActions.checkArrival(session, client, route);
        collectible.tick(client, session, destination);
        hud.tick(client, session.repository().view().catalog(), settings, destination, route.status(), styles.get());
    }

    private void updateTurbo(Minecraft client) {
        long press = session.miningPress();
        if (turboPlayer != client.player) {
            turboPlayer = client.player;
            turbo.leaveGameplay(press);
        }
        if (!turboGameplay(client)) {
            turbo.leaveGameplay(press);
            return;
        }
        boolean miningBlock = client.options.keyAttack.isDown() && client.hitResult != null
                && client.hitResult.getType() == HitResult.Type.BLOCK && !client.player.isUsingItem()
                && !client.player.isSpectator();
        var overlay = (BossHealthOverlayAccess) client.gui.hud.getBossOverlay();
        bossNames.clear();
        for (var bar : overlay.exilesPlus$events().values()) bossNames.add(bar.getName());
        turbo.poll(bossNames, Util.getMillis(), styles, press, miningBlock);
    }

    private boolean turboGameplay(Minecraft client) {
        return session.hudActive(client)
                && client.gui.screen() == null && client.gui.overlay() == null && !client.gui.hud.isHidden()
                && client.isWindowActive() && client.mouseHandler.isMouseGrabbed();
    }

    @Override public void hud(GuiGraphicsExtractor g) { drawHud(g); }
    @Override public void pickaxeUpgrades(GuiGraphicsExtractor g) { MineHud.renderUpgrades(g, session); }

    @Override public boolean dismissTurbo(Minecraft client) {
        if (!turboGameplay(client) || !turbo.dismiss(styles, session.miningPress(), client.hasShiftDown())) return false;
        styles.flush();
        return true;
    }

    boolean drawHud(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        var screen = client.gui.screen();
        boolean gameplay = screen == null;
        if (session.hudActive(client) && (gameplay || screen instanceof PauseScreen) && !client.gui.hud.isHidden()) {
            var style = styles.get();
            if (style.showsTurbo() && turboGameplay(client)) {
                TurboHud.draw(g, client.font, turbo, Util.getMillis(), style.permanentTurboDismiss());
            }
            if (attackWarning.active() && styles.get().attackWarning()) {
                g.blitSprite(GuiPipeline.TEXTURED, ATTACK_VIGNETTE, 0, 0, g.guiWidth(), g.guiHeight());
            }
            var map = route == null ? null : MinimapHud.render(g, session, route.line(), menuKey.progress(client));
            int seconds = session.combatSeconds();
            boolean combat = seconds > 0;
            var obstacles = MineHud.render(g, session, map, seconds);
            if (route != null) {
                hud.render(client, g, collectible.render(client, g, combat), obstacles, combat);
                if (gameplay) input.sample(client, hud.aimed(), combat);
                else input.cancel();
            }
            return true;
        }
        return false;
    }

    int labelCount() { return hud.count(); }

    @Override public void extract(ClientLevel level, LevelRenderState state, float partialTick) {
        var gui = Minecraft.getInstance().gui;
        if (route != null && this.level == level && !gui.hud.isHidden() && !MapBrowser.isMap(gui.screen())) {
            trail.extract(state, partialTick, route.line(), styles.get().leadArrow(), collectible.highlight());
        } else trail.hide(state);
    }

    @Override public void submit(LevelRenderState state, PoseStack stack, SubmitNodeCollector collector) { trail.submit(state, stack, collector); }
    @Override public String status() { return route == null ? "OFF" : route.status().name(); }
}
