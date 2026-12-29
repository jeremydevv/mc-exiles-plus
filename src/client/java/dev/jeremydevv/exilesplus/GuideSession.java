package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.chat.ChatPreferences;
import dev.jeremydevv.exilesplus.counters.ObjectiveCounters;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeReader;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance;
import dev.jeremydevv.exilesplus.poi.GuidePreferences;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.CollectibleJourney;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.mines.MineLayout;
import dev.jeremydevv.exilesplus.mines.MineTimers;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.shop.StockPrices;
import dev.jeremydevv.exilesplus.shop.StockLookup;
import dev.jeremydevv.exilesplus.poi.MillenniumCache;
import dev.jeremydevv.exilesplus.update.ModUpdates;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

/** The catalog, selection and settings survive screen closes and local guide rebuilds. */
public final class GuideSession implements AutoCloseable {
    private static final Pattern SERVER = Pattern.compile("(?i)(?:play\\.)?minebounds\\.com\\.?(?::[0-9]{1,5})?");
    private final java.util.concurrent.ScheduledExecutorService files =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("Exiles+ settings").factory());
    private final java.util.concurrent.ExecutorService network =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Exiles+ map").factory());
    private final GuidePreferences preferences;
    private final ChatPreferences chatPreferences;
    private final ModUpdates updates = new ModUpdates();
    private final PoiRepository repository;
    private final Collectibles collectibles;
    private final CollectibleJourney journey;
    private final CollectibleObserver observer;
    private final MineLayout mineLayout;
    private final ObjectiveCounters counters = new ObjectiveCounters();
    private final PickaxeReader pickaxeReader = new PickaxeReader();
    private final ShardBalance shards = new ShardBalance();
    private PickaxeReader.Snapshot pickaxe;
    private int pickaxePoll;
    private boolean sendingBalance;
    private final MineTimers mineTimers = new MineTimers();
    private final MineObservations mineObservations = new MineObservations();
    private final CombatTimer combat = new CombatTimer();
    private final CombatHud combatHud = new CombatHud();
    private LocalPlayer combatPlayer;
    private final MillenniumCache millennium;
    private PoiCatalog mineScheduleCatalog;
    private ClientLevel level;
    private ClientLevel hudLevel;
    private LocalPlayer hudPlayer;
    private String address;
    private boolean minebounds;
    private String selected;
    private record WarpWalk(WikiPoi goal, WikiPoi via, net.minecraft.client.multiplayer.ClientPacketListener connection,
                            long expires) { }
    private WarpWalk warpWalk;

    public void continueWalkAfterWarp(Minecraft client, WikiPoi goal, WikiPoi via) {
        if (goal.equals(destination()) && client.player != null)
            warpWalk = new WarpWalk(goal, via, client.player.connection, System.nanoTime() + 15_000_000_000L);
    }
    private long attackPress;
    private long miningPress;

    public GuideSession(Path gameDirectory) {
        collectibles = new Collectibles(gameDirectory.resolve("config/exiles-plus/collectibles"), files);
        journey = new CollectibleJourney(collectibles);
        observer = new CollectibleObserver(this);
        mineLayout = MineLayout.load(gameDirectory);
        millennium = new MillenniumCache(gameDirectory.resolve("exiles-plus/cache/millennium-opening.txt"), files);
        preferences = new GuidePreferences(gameDirectory.resolve("config/exiles-plus/guide.json"), files);
        chatPreferences = new ChatPreferences(gameDirectory.resolve("config/exiles-plus/chat.json"), files);
        repository = new PoiRepository(gameDirectory.resolve("exiles-plus/cache/points.json"), network);
    }

    public GuidePreferences preferences() { return preferences; }
    public ChatPreferences chatPreferences() { return chatPreferences; }
    public ModUpdates updates() { return updates; }
    public PoiRepository repository() { return repository; }
    public Collectibles collectibles() { return collectibles; }
    CollectibleObserver observer() { return observer; }

    void attackPress(Minecraft client, int clicks) {
        if (clicks > 0 && hudActive(client)) attackPress++;
    }

    void attackBlock(net.minecraft.world.entity.player.Player player, Level world) {
        if (hudLevel != null && world == hudLevel && player == hudPlayer && !player.isSpectator())
            miningPress = attackPress;
    }

    public long miningPress() { return miningPress; }
    public CollectibleJourney journey() { return journey; }
    public Spot collectibleAnchor() { return observer.anchor(destination()); }
    public void openCollectibleProgress(Minecraft client) {
        if (!active() || client.level != level || client.player == null || !collectibles.ready()
                || !collectibles.matches(client.player.getUUID())) return;
        observer.requestSync();
        client.gui.setScreen(null);
        client.player.connection.sendCommand("collectibles");
    }
    public MineLayout mineLayout() { return mineLayout; }
    public ObjectiveCounters counters() { return counters; }
    public PickaxeReader.Snapshot pickaxe() { return pickaxe; }
    public ShardBalance shards() { return shards; }
    public MineTimers mineTimers() { return mineTimers; }
    public GuideSettings settings() { return preferences.get(); }
    public ClientLevel level() { return level; }
    public boolean active() { return level != null; }

    /** The gameplay HUD follows the player into instances. Navigation stays on the public map. */
    public boolean hudActive(Minecraft client) {
        return hudLevel != null && hudLevel == client.level && hudPlayer == client.player;
    }

    static boolean supportsHud(boolean minebounds, boolean hasPlayer, ResourceKey<Level> dimension) {
        return minebounds && hasPlayer && dimension != null;
    }

    static boolean supportsNavigation(ResourceKey<Level> dimension) {
        return Level.OVERWORLD.equals(dimension);
    }

    void observeDamage(Minecraft client, ClientboundDamageEventPacket packet) {
        var player = client.player;
        if (!hudActive(client) || player != combatPlayer
                || !player.isAlive() || player.isSpectator()) return;
        var victim = hudLevel.getEntity(packet.entityId());
        combat.damage(player, victim, packet.getSource(hudLevel), Util.getMillis());
    }

    public int combatSeconds() { return combat.seconds(Util.getMillis()); }
    public WikiPoi destination() {
        if (journey.active()) return journey.target();
        if (selected == null) return null;
        var poi = repository.view().catalog().get(selected);
        return poi != null ? poi : collectibles.point(selected);
    }
    public void stop() {
        warpWalk = null;
        selected = null;
        journey.stop();
    }

    public boolean startJourney(Region region, Minecraft client) {
        return startJourney(region, null, client);
    }

    public boolean startJourney(Region region, CollectibleKind type, Minecraft client) {
        var p = client.player;
        if (!active() || p == null || !collectibles.matches(p.getUUID())
                || !journey.start(region, type, p.getX(), p.getY(), p.getZ())) return false;
        selected = null;
        warpWalk = null;
        return true;
    }

    public void skipCollectible(Minecraft client) {
        if (active() && client.player != null) advance(client, true, null);
    }

    private void advance(Minecraft client, boolean skip, String claim) {
        var p = client.player;
        var result = journey.advance(skip, p.getX(), p.getY(), p.getZ());
        String message = switch (result) {
            case FINISHED -> "Journey ended · " + collectibles.count(Region.ALL) + "/" + Region.ALL.total + " found";
            case SKIPPED_ALL -> "Journey ended · Skipped stops are still missing";
            case NEXT -> (skip ? "Skipped" : "Found") + " · Next up  " + journey.target().name();
            default -> claim == null ? null : "Found · " + claim;
        };
        if (message != null) client.gui.hud.setOverlayMessage(Component.literal(message), false);
    }

    public boolean select(WikiPoi point) {
        if (!active() || point == null || !(point.equals(repository.view().catalog().get(point.id())) || point.equals(collectibles.point(point.id())))) return false;
        warpWalk = null;
        // An explicit destination takes priority over passive marker filters.
        journey.stop();
        selected = point.id();
        return true;
    }

    static boolean accepts(String address) {
        return address != null && SERVER.matcher(address).matches();
    }

    void tick(Minecraft client) {
        var server = client.getCurrentServer();
        String ip = server == null ? null : server.ip;
        if (!java.util.Objects.equals(ip, address)) {
            address = ip;
            minebounds = accepts(ip);
        }
        var dimension = client.level == null ? null : client.level.dimension();
        var gameplay = supportsHud(minebounds, client.player != null, dimension) ? client.level : null;
        var current = gameplay != null && supportsNavigation(dimension) ? gameplay : null;
        var fighter = gameplay != null && client.player.isAlive() && !client.player.isSpectator() ? client.player : null;
        if (hudLevel != gameplay || combatPlayer != fighter) {
            combat.clear();
            combatHud.reset(attackPress);
            combatPlayer = fighter;
        }
        if (warpWalk != null && (client.getConnection() != warpWalk.connection || !minebounds
                || System.nanoTime() >= warpWalk.expires || client.player != null && !client.player.isAlive())) warpWalk = null;
        if (hudLevel != gameplay || gameplay != null && hudPlayer != client.player) {
            if (hudLevel != null) millennium.update(mineTimers.millenniumOpening());
            hudLevel = gameplay;
            hudPlayer = gameplay == null ? null : client.player;
            counters.clear();
            clearPickaxe();
            shards.reset();
            mineObservations.reset();
            mineTimers.clear();
            if (gameplay != null && millennium.opening() != null) {
                mineTimers.restoreMillenniumOpening(millennium.opening(), System.currentTimeMillis());
            }
        }
        if (level != current || current != null && !collectibles.matches(client.player.getUUID())) {
            level = current;
            // A warp may replace the current level before its landing is observed.
            selected = null;
            journey.stop();
            observer.reset();
        }
        collectibles.player(current == null ? null : client.player.getUUID());
        StockPrices.tick(minebounds ? client : null, repository.view().catalog());
        StockLookup.tick(client, minebounds);
        if (!hudActive(client)) return;
        if (active() && warpWalk != null && warpWalk.via.distanceSquared(client.player.getX(), client.player.getY(), client.player.getZ()) <= 16 * 16) {
            var goal = warpWalk.goal;
            warpWalk = null;
            if (selected == null && !journey.active()) select(goal);
        }
        if (fighter == null || client.gui.screen() != null || client.gui.overlay() != null
                || !client.isWindowActive() || !client.mouseHandler.isMouseGrabbed()) {
            combatHud.reset(attackPress);
        } else if (combatHud.attacked(client, attackPress)) {
            combat.hit(Util.getMillis());
        }
        if (active()) {
            String claim = observer.tick(client);
            if (journey.active() || claim != null) advance(client, false, claim);
            if (selected != null && collectibles.found(selected)) stop();
        }
        repository.updateIfDue();
        var catalog = repository.view().catalog();
        if (catalog != mineScheduleCatalog) {
            mineScheduleCatalog = catalog;
            for (var event : MineEvent.values()) {
                var point = catalog.get(event.mapId());
                if (point != null && point.schedule() != null) {
                    var schedule = point.schedule();
                    mineTimers.putSchedule(event, schedule.start(), schedule.open(), schedule.closed());
                }
            }
        }
        if (mineLayout.pickaxeVisible()) {
            if (--pickaxePoll <= 0) {
                pickaxe = pickaxeReader.read(client).orElse(null);
                pickaxePoll = 5;
            }
        } else if (pickaxePoll != 0) {
            clearPickaxe();
        }
        boolean listDown = client.options.keyPlayerList.isDown() && client.gui.screen() == null
                && client.gui.overlay() == null && client.isWindowActive();
        if (walletActive(client) && client.player.isAlive() && !client.player.isSpectator()
                && shards.tick(client, listDown, pickaxe != null)) requestBalance(client);
        counters.tick(client.player.getInventory());
        mineObservations.tick(client, mineTimers, active());
        millennium.update(mineTimers.millenniumOpening());
        if (selected != null && destination() == null) stop();
    }

    private boolean walletActive(Minecraft client) {
        return hudActive(client) && client.player != null && client.getConnection() == client.player.connection
                && GuideRuntime.onMineBounds();
    }

    private void requestBalance(Minecraft client) {
        sendingBalance = true;
        try {
            client.player.connection.sendCommand("bal");
        } finally {
            sendingBalance = false;
        }
    }

    void manualCommand(String command) {
        // The wallet owns filtering only for its own background query.
        if (!sendingBalance && walletActive(Minecraft.getInstance())) shards.manualRequest(command, System.nanoTime());
    }

    boolean hideBalance(Component message, boolean overlay) {
        var client = Minecraft.getInstance();
        return !overlay && walletActive(client)
                && shards.receive(message, client.player.getGameProfile().name(),
                        account -> possibleWalletAlias(client, account), System.nanoTime());
    }

    private static boolean possibleWalletAlias(Minecraft client, String account) {
        var connection = client.player.connection;
        var named = connection.getPlayerInfo(account);
        if (named != null && !named.getProfile().id().equals(client.player.getUUID())) return false;
        for (var player : connection.getListedOnlinePlayers()) {
            var label = player.getTabListDisplayName();
            if (label != null && !player.getProfile().id().equals(client.player.getUUID())
                    && label.getString().strip().equalsIgnoreCase(account)) return false;
        }
        var self = connection.getPlayerInfo(client.player.getUUID());
        var display = self == null ? null : self.getTabListDisplayName();
        if (display == null) return true;
        String name = display.getString().strip();
        return !name.matches("[A-Za-z0-9_]{1,16}") || name.equals(account)
                || name.equals(client.player.getGameProfile().name());
    }

    private void clearPickaxe() {
        pickaxeReader.reset();
        pickaxe = null;
        pickaxePoll = 0;
    }

    @Override public void close() {
        updates.close();
        if (hudLevel != null) millennium.update(mineTimers.millenniumOpening());
        repository.close();
        network.shutdownNow();
        files.shutdown();
        try {
            files.awaitTermination(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }
}
