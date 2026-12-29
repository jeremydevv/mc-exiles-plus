package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.phys.Vec3;

/** Owns one requested server menu. Vanilla applies its packets while the map keeps focus. */
final class MapWarpRefresh {
    static final long TIMEOUT = 5_000_000_000L;
    private static final long PAGE_DWELL = 900_000_000L;
    private static MapWarpRefresh current;
    private static boolean sending;
    private static ClosedWindow retired;

    private record ClosedWindow(ClientPacketListener connection, int id, long until) {}
    private final Minecraft client;
    private final GuideSession session;
    private final LocalPlayer player;
    private final Vec3 origin;
    private long deadline;
    private final Set<Set<String>> pages = new HashSet<>();
    private WikiScreen map;
    private WikiPoi target;
    private long expected;
    private MapWarpShortcut.Suggestion confirmed;
    private AbstractContainerMenu container;
    private Component title;
    private boolean dirty, readable, clicked;
    private boolean complete = true;
    private long updatedAt, turnDeadline;
    private Set<String> turningFrom;

    private MapWarpRefresh(Minecraft client, GuideSession session, WikiScreen map, long now) {
        this.client = client;
        this.session = session;
        this.map = map;
        player = client.player;
        origin = player.position();
        deadline = now + TIMEOUT;
    }

    // A target with no expected price requests a quote only. A new gesture is needed to travel.
    static boolean start(Minecraft client, GuideSession session, WikiScreen map, WikiPoi target, long expected,
                         MapWarpShortcut.Suggestion confirmed) {
        if (!session.active() || client.level != session.level() || client.player == null || client.gameMode == null
                || !client.player.isAlive() || client.player.isSpectator() || client.gui.screen() != map
                || client.gui.overlay() != null || client.player.connection != client.getConnection()) return false;
        long now = System.nanoTime();
        var job = current;
        if (job != null) {
            if (!job.valid(client.getConnection()) || !job.origin.equals(client.player.position())) {
                job.finish(true);
            } else if (job.clicked || now >= job.deadline) {
                return false;
            } else if (job.map == null || job.map == map) {
                job.map = map;
                if (target == null || job.expected >= 0 && job.target != null) return false;
                // A priced target on an earlier page needs a fresh visit for its actual slot.
                if (job.pages.stream().anyMatch(keys -> keys.contains(MapWarp.key(target)))) job.finish(true);
                else {
                    if (!target.equals(job.target)) job.deadline = now + TIMEOUT;
                    job.target = target;
                    job.expected = expected;
                    job.confirmed = confirmed;
                    return true;
                }
            } else return false;
        }
        if (client.player.containerMenu != client.player.inventoryMenu || !client.player.inventoryMenu.getCarried().isEmpty()
                || target == null && MapWarp.menu.fresh(client)) return false;
        job = new MapWarpRefresh(client, session, map, now);
        job.target = target;
        job.expected = expected;
        job.confirmed = confirmed;
        current = job;
        MapWarp.menu.beginRefresh(client);
        sending = true;
        try {
            MapWarp.request(client);
        } finally {
            sending = false;
        }
        return true;
    }

    private boolean valid(ClientPacketListener connection) {
        return connection != null && client.player == player && player.connection == connection
                && client.getConnection() == connection && session.active() && client.level == session.level()
                && client.level == player.level() && player.isAlive();
    }

    static boolean busy() {
        var job = current;
        return job != null && job.map != null && System.nanoTime() < job.deadline;
    }

    static void outgoing(String command) {
        if (sending || current == null) return;
        String root = command.strip().split(" ", 2)[0];
        if (root.equalsIgnoreCase("warp") || root.equalsIgnoreCase("warps")) current.finish(true);
    }

    static void leaving(WikiScreen map) {
        var job = current;
        if (job == null || job.map != map) return;
        job.map = null;
        job.target = null;
        job.confirmed = null;
        // The command is already on the wire. A late, recognized reply can be closed quietly.
        if (job.container != null) job.finish(true);
    }

    static boolean open(Minecraft client, ClientPacketListener connection, ClientboundOpenScreenPacket packet) {
        int id = packet.getContainerId();
        if (retired != null && retired.connection == connection && retired.id == id) retired = null;
        var job = current;
        if (job == null || !job.valid(connection)) return false;
        var player = client.player;
        if (job.clicked || !(player.containerMenu == player.inventoryMenu || job.ownsContainer())
                || !player.containerMenu.getCarried().isEmpty() || !isChest(packet.getType())
                || !MapWarp.menu.namedMenu(packet.getTitle().getString())) {
            // Vanilla is opening another menu and will install its own model and screen.
            job.finish(false);
            return false;
        }
        if (job.ownsContainer() && job.container.containerId != id)
            retired = new ClosedWindow(connection, job.container.containerId, System.nanoTime() + TIMEOUT);
        job.container = packet.getType().create(id, player.getInventory());
        player.containerMenu = job.container;
        job.title = packet.getTitle();
        job.dirty = true;
        job.readable = false;
        job.updatedAt = System.nanoTime();
        if (job.map == null || client.gui.screen() != job.map || job.updatedAt >= job.deadline) job.finish(true);
        return true;
    }

    static boolean isChest(MenuType<?> type) {
        return type == MenuType.GENERIC_9x1 || type == MenuType.GENERIC_9x2 || type == MenuType.GENERIC_9x3
                || type == MenuType.GENERIC_9x4 || type == MenuType.GENERIC_9x5 || type == MenuType.GENERIC_9x6;
    }

    // Coalesce bursts of full-content and individual slot packets into one parse per client tick.
    static void updated(Minecraft client, ClientPacketListener connection, int id) {
        var job = current;
        if (job != null && job.client == client && job.valid(connection) && job.ownsContainer()
                && job.container.containerId == id) job.dirty = true;
    }

    static boolean closed(Minecraft client, ClientPacketListener connection, int id) {
        if (retired != null && retired.connection == connection && retired.id == id) {
            boolean recent = System.nanoTime() < retired.until;
            retired = null;
            if (recent) return true;
        }
        var job = current;
        if (job == null || job.client != client || !job.valid(connection) || !job.ownsContainer()
                || job.container.containerId != id) return false;
        boolean paidClick = job.clicked;
        job.player.containerMenu = job.player.inventoryMenu;
        job.container = null;
        job.readable = false;
        if (job.turningFrom == null || paidClick) job.finish(false);
        return !paidClick || client.gui.screen() != job.map;
    }

    private boolean ownsContainer() { return container != null && player.containerMenu == container; }

    static boolean tick(Minecraft client, GuideSession session) {
        var job = current;
        if (job == null) return false;
        if (session != job.session || !job.valid(client.getConnection())) {
            job.finish(job.player.connection == client.getConnection());
            return false;
        }
        long now = System.nanoTime();
        if (job.container == null) {
            // Stop showing "Checking" at the deadline. Keep a short bounded window for a late open.
            if (now >= job.deadline + TIMEOUT || job.turningFrom != null && now >= job.turnDeadline)
                job.finish(false);
        } else if (!job.ownsContainer()) {
            job.finish(false);
        } else if (job.map == null || client.gui.screen() != job.map || now >= job.deadline
                || !job.origin.equals(job.player.position()) || (job.clicked || job.turningFrom != null) && now >= job.turnDeadline) {
            boolean traveled = job.clicked && !job.origin.equals(job.player.position()) && client.gui.screen() == job.map;
            job.finish(true);
            if (traveled) client.gui.setScreen(null);
        } else if (!job.clicked) {
            job.read(now);
        }
        return current != null;
    }

    private void read(long now) {
        if (dirty) {
            dirty = false;
            readable = MapWarp.menu.inspect(client, container, title);
            updatedAt = now;
        }
        if (!readable || !MapWarp.menu.settled(now)) return;
        var keys = MapWarp.menu.pageKeys();
        if (turningFrom != null && turningFrom.equals(keys)) return;
        turningFrom = null;
        String key = MapWarp.key(target);
        if (key != null && keys.contains(key) && MapWarp.menu.offer(key).status() != MapWarp.Status.UNKNOWN) {
            if (expected >= 0) {
                submit(key, now);
                return;
            }
            target = null;
            key = null;
        }
        // Display each priced entry as soon as it arrives. Give slow slot updates time before
        // navigating away, and keep a specifically requested unquoted mine open until the deadline.
        if (now - updatedAt < PAGE_DWELL) return;
        int next = MapWarp.menu.page(container, true);
        if (key != null && (next == -1 || key.length() == 1 && MapWarp.menu.mineGrid(title, container))) return;
        boolean fullPage = MapWarp.menu.completePage(container, pages.isEmpty());
        if (next == -1 && !fullPage) return;
        complete &= fullPage;
        if (!container.getCarried().isEmpty()) { finish(true); return; }
        if (next == -1 && complete) MapWarp.menu.completeVisit();
        if (next < 0 || pages.size() >= 12 || !pages.add(keys)) {
            finish(true);
            return;
        }
        turningFrom = keys;
        turnDeadline = now + 1_500_000_000L;
        MapWarp.menu.beginPageTurn();
        click(next);
    }

    private void submit(String key, long now) {
        int slot = MapWarp.menu.slot(client, container, title, target, expected);
        if (slot < 0) MapWarp.changed(key);
        if (!container.getCarried().isEmpty() || !dispatch(slot, () -> map.acceptWarpClick(target, confirmed), index -> {
            clicked = true;
            MapBrowser.notify(MapBrowser.Event.WARP_ACTION);
            turnDeadline = now + 2_000_000_000L;
            click(index);
        })) finish(true);
    }

    static boolean dispatch(int slot, java.util.function.BooleanSupplier accepted, java.util.function.IntConsumer click) {
        if (slot < 0 || !accepted.getAsBoolean()) return false;
        click.accept(slot);
        return true;
    }

    private void click(int slot) {
        client.gameMode.handleContainerInput(container.containerId, slot, 0, ContainerInput.PICKUP, player);
    }

    private void finish(boolean closeOnServer) {
        if (ownsContainer()) {
            int id = container.containerId;
            player.containerMenu = player.inventoryMenu;
            if (closeOnServer && client.getConnection() == player.connection) {
                retired = new ClosedWindow(player.connection, id, System.nanoTime() + TIMEOUT);
                player.connection.send(new ServerboundContainerClosePacket(id));
            }
        }
        if (current == this) {
            current = null;
            MapWarp.menu.endRefresh();
        }
    }

    static void disconnect() {
        if (current != null) current.finish(false);
        retired = null;
    }
}
