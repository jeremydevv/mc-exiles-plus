package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.update.ModUpdates.Mode;
import dev.jeremydevv.exilesplus.update.ModUpdates.Phase;
import dev.jeremydevv.exilesplus.update.ModUpdates.View;
import net.minecraft.client.gui.screens.Screen;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class UpdateScreen extends MenuScreen {
    static final String INSTALL_HINT = "Download from Modrinth, verify the file and install it when Minecraft closes.";
    private MenuButton action, checks, automatic;
    private View state;
    private String title, detail, label, autoDetail;
    private int color;

    UpdateScreen(Screen parent, GuideSession session) {
        super(parent, session, "Updates");
    }

    static String homeLabel(View view) {
        return switch (view.phase()) {
            case AVAILABLE -> view.offer() ? "Update to " + view.next() : "";
            case DOWNLOADING -> "Downloading " + view.next();
            case READY -> "Restart for " + view.next();
            case FAILED -> "Update failed · Details";
            default -> "";
        };
    }

    static String summary(View view) {
        return switch (view.phase()) {
            case STARTING -> "Starting…";
            case IDLE -> "v" + view.installed() + " · Manual checks";
            case CHECKING -> "Checking Modrinth…";
            case UNPUBLISHED -> "v" + view.installed() + " · No release yet";
            case CURRENT -> "v" + view.installed() + " · Up to date";
            case AVAILABLE -> "v" + view.installed() + " → v" + view.next();
            case DOWNLOADING -> "Downloading v" + view.next();
            case READY -> "Restart for v" + view.next();
            case OFFLINE -> "Can't reach Modrinth";
            case FAILED -> "Update failed · Kept v" + view.installed();
        };
    }

    @Override MenuLayout menuLayout() { return MenuLayout.updates(width, height); }

    @Override void buildContent() {
        var updater = session.updates();
        action = button(layout.fullRow(0, 3), "Check for updates", () -> {
            if (state != updater.view()) return;
            if (state.offer()) updater.install();
            else updater.check();
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.DOWNLOAD, color, title, detail, End.ACTION, label, hot, active));
        checks = button(layout.fullRow(1, 3), "Check automatically", () -> {
            updater.mode(state.mode() == Mode.MANUAL ? Mode.NOTIFY : Mode.MANUAL);
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.REFRESH, BLUE, "Check automatically",
                "At launch and while playing", state.mode() == Mode.MANUAL ? End.OFF : End.ON, "", hot, active));
        automatic = button(layout.fullRow(2, 3), "Auto-install", () -> {
            updater.mode(state.mode() == Mode.AUTOMATIC ? Mode.NOTIFY : Mode.AUTOMATIC);
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.DISPLAY, MINT, "Auto-install", autoDetail,
                state.mode() == Mode.AUTOMATIC ? End.ON : End.OFF, "", hot, active));
    }

    @Override void updateContent() {
        state = session.updates().view();
        title = state.offer() ? "Update available" : state.phase() == Phase.READY ? "Update ready" : "Exiles+";
        detail = summary(state);
        if (state.phase() == Phase.AVAILABLE && !state.writable()) detail = "v" + state.next() + " on Modrinth";
        label = switch (state.phase()) {
            case STARTING, CHECKING -> "Checking";
            case AVAILABLE -> state.offer() ? "Update" : "Check";
            case READY -> "Verified";
            case DOWNLOADING -> "Working";
            case OFFLINE, FAILED -> "Retry";
            default -> "Check";
        };
        color = switch (state.phase()) {
            case READY, CURRENT -> MINT;
            case FAILED, OFFLINE -> CORAL;
            default -> GOLD;
        };
        action.active = !state.busy() && state.phase() != Phase.READY;
        action.describe(title + " · " + detail + " · " + label, state.offer() ? INSTALL_HINT
                : state.phase() == Phase.READY ? "Minecraft will apply the update on exit."
                : "Check Modrinth for stable Fabric releases for this Minecraft version.");
        checks.active = state.phase() != Phase.STARTING;
        checks.describe("Check automatically " + (state.mode() == Mode.MANUAL ? "off" : "on"),
                "Check Modrinth in the background. Turn off to check manually.");
        automatic.active = state.writable() && state.mode() != Mode.MANUAL;
        autoDetail = state.saveError() ? "Could not save settings" : !state.writable() ? "Player installs only"
                : state.mode() == Mode.MANUAL ? "Enable automatic checks first" : "Apply stable updates on exit";
        automatic.describe("Auto-install " + (state.mode() == Mode.AUTOMATIC ? "on" : "off"), INSTALL_HINT);
    }

    @Override public void tick() {
        super.tick();
        if (state != session.updates().view()) updateContent();
    }

    @Override void drawContent(MenuArt art) { }
}
