package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The most recent prices the server listed at this position, across visited warp-menu pages. */
final class MapWarpMenu {
    private static final Identifier RANK_FONT = Identifier.fromNamespaceAndPath("minebounds", "letter_rank");
    private static final Identifier GLYPH_FONT = Identifier.fromNamespaceAndPath("nexo", "glyphs");
    private static final Identifier GLYPH_TABLE = Identifier.fromNamespaceAndPath("nexo", "font/glyphs.json");
    private MapWarpPrices.Glyphs glyphs = MapWarpPrices.Glyphs.EMPTY;
    private static final long REUSE = 5_000_000_000L;
    static final long DISPLAY = 60_000_000_000L;
    private final java.util.Set<String> unlocked = new java.util.HashSet<>();
    private final Map<String, MapWarp.Offer> offers = new HashMap<>();
    private final Map<String, Long> timestamps = new HashMap<>();
    private final Map<String, MapWarp.Offer> visit = new HashMap<>();
    private long completedAt;
    private boolean complete;
    private AbstractContainerMenu fullContents;

    void contents(AbstractContainerMenu menu, int size) {
        fullContents = size == menu.slots.size() ? menu : null;
        if (active == menu) revision = -1;
    }

    private ClientLevel level;
    private net.minecraft.client.player.LocalPlayer owner;
    private Vec3 origin;
    private AbstractContainerMenu active;
    private boolean namedMenu, confirmedPage, newVisit;
    private String currentTitle;
    private boolean refreshing;
    private int revision = -1;
    private long changedAt;
    private ItemStack[] items = new ItemStack[0];

    MapWarp.Offer offer(String key) {
        return offer(key, System.nanoTime());
    }

    MapWarp.Offer offer(String key, long now) {
        var offer = offers.get(key);
        if (offer != null && now - timestamps.get(key) < DISPLAY) return offer;
        var status = unlocked.contains(key) ? MapWarp.Status.UNLOCKED
                : complete && now - completedAt < DISPLAY && offer == null
                ? MapWarp.Status.NOT_LISTED : MapWarp.Status.UNKNOWN;
        return new MapWarp.Offer(OptionalLong.empty(), key, status);
    }

    boolean fresh(Minecraft client) {
        return samePosition(client) && reusable(System.nanoTime());
    }

    boolean reusable(long now) {
        return complete && now - completedAt < REUSE
                && timestamps.values().stream().allMatch(time -> now - time < REUSE);
    }

    private boolean samePosition(Minecraft client) {
        return owner != null && owner == client.player && level == client.level
                && origin != null && origin.equals(owner.position());
    }

    void completeVisit() {
        offers.clear();
        offers.putAll(visit);
        timestamps.keySet().retainAll(visit.keySet());
        complete = true;
        completedAt = System.nanoTime();
        refreshing = false;
    }

    void loadGlyphs(net.minecraft.server.packs.resources.ResourceManager resources) {
        var next = MapWarpPrices.Glyphs.EMPTY;
        for (var resource : resources.getResourceStack(GLYPH_TABLE)) {
            try (var reader = resource.openAsReader()) {
                next = next.overlay(MapWarpPrices.Glyphs.read(reader));
            } catch (java.io.IOException | RuntimeException ignored) {
                // Without a readable table only explicit text labels can identify a mine.
                next = MapWarpPrices.Glyphs.EMPTY;
            }
        }
        if (!next.equals(glyphs)) clear();
        glyphs = next;
    }

    boolean namedMenu(String title) { return glyphs.namedMenu(title); }

    private void clearOffers() {
        offers.clear();
        timestamps.clear();
        visit.clear();
        complete = false;
    }

    void clear() {
        clearOffers();
        unlocked.clear();
        refreshing = false;
        fullContents = null;
        level = null;
        owner = null;
        origin = null;
        active = null;
        items = new ItemStack[0];
        confirmedPage = false;
        liveSlots = new Listings();
    }

    void tick(Minecraft client, GuideSession session) {
        var player = client.player;
        if (!session.active() || player == null || client.level != session.level()) {
            if (level != null) clear();
            return;
        }
        if (level != client.level || owner != player) {
            clear();
            level = client.level;
            owner = player;
        }
        if (origin != null && !samePosition(client)) {
            clearOffers();
            confirmedPage = false;
            if (player.containerMenu != active) origin = null;
        }
        var current = client.gui.screen() instanceof AbstractContainerScreen<?> container
                && container.getMenu() == player.containerMenu && container.getMenu() != player.inventoryMenu
                ? container : null;
        if (current == null) {
            active = null;
            confirmedPage = false;
            return;
        }
        var menu = current.getMenu();
        if (inspect(client, menu, current.getTitle()) && !complete && settled(System.nanoTime())
                && completePage(menu, true) && page(menu, true) == -1) completeVisit();
    }

    void beginRefresh(Minecraft client) {
        if (owner != client.player || level != client.level) clear();
        else if (!samePosition(client)) clearOffers();
        beginRefresh();
        owner = client.player;
        level = client.level;
        origin = owner == null ? null : owner.position();
    }

    void beginRefresh() {
        offers.entrySet().removeIf(entry -> !entry.getValue().direct());
        timestamps.keySet().retainAll(offers.keySet());
        visit.clear();
        complete = false;
        active = null;
        fullContents = null;
        confirmedPage = false;
        refreshing = true;
    }

    boolean inspect(Minecraft client, AbstractContainerMenu menu, Component title) {
        var player = client.player;
        if (player == null || client.level == null || player.containerMenu != menu || menu == player.inventoryMenu)
            return false;
        if (owner != null && (owner != player || level != client.level)) clear();
        owner = player;
        level = client.level;
        if (origin != null && !samePosition(client)) {
            clearOffers();
            confirmedPage = false;
            if (active == menu) return false;
            origin = null;
        }
        if (origin == null) origin = player.position();
        return inspect(menu, title, player.getInventory());
    }

    void endRefresh() {
        refreshing = false;
        active = null;
        fullContents = null;
        confirmedPage = false;
        liveSlots = new Listings();
        items = new ItemStack[0];
    }

    boolean mineGrid(Component title, AbstractContainerMenu menu) {
        return menu.slots.size() == 81 && "mines".equals(glyphs.background(title.getString()));
    }

    void beginPageTurn() {
        fullContents = null;
        complete = false;
        confirmedPage = false;
        liveSlots = new Listings();
    }

    boolean inspect(AbstractContainerMenu menu, Component title, Object inventory) {
        boolean opened = menu != active || !title.getString().equals(currentTitle);
        if (opened) {
            currentTitle = title.getString();
            newVisit = !refreshing;
            confirmedPage = false;
            active = menu;
            namedMenu = namedMenu(title.getString());
            revision = -1;
            items = new ItemStack[menu.slots.size()];
        }
        boolean changed = opened || revision != menu.getStateId();
        for (var slot : menu.slots) {
            if (!Listings.serverSlot(slot.container, inventory)) continue;
            var stack = slot.getItem();
            if (changed(items[slot.index], stack)) {
                items[slot.index] = stack.copy();
                changed = true;
            }
        }
        if (!changed) return confirmedPage;
        int controls = navigation(items);
        changedAt = System.nanoTime();
        revision = menu.getStateId();
        if (!namedMenu && !glyphs.menu(title.getString())) {
            confirmedPage = false;
            return false;
        }
        var previous = liveSlots;
        boolean updating = !opened && confirmedPage && previous.navigation == controls;
        var page = new Listings();
        page.navigation = controls;
        boolean verifiedRankEntry = false;
        liveSlots = page;
        confirmedPage = false;
        for (int index = 0; index < items.length; index++) {
            var stack = items[index];
            if (stack == null || stack.isEmpty()) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) {
                var name = stack.getHoverName();
                if (rankLetter(name) != null || MapWarpPrices.key(name.getString(), java.util.List.of(), glyphs) != null)
                    page.incomplete = true;
                continue;
            }
            var name = stack.getHoverName();
            var rank = rankLetter(name);
            var lines = lore.lines().stream().map(MapWarpMenu::currentText).toList();
            var key = MapWarpPrices.key(name.getString(), lines, glyphs);
            if (rank != null) {
                if (key != null && !rank.equals(key)) {
                    page.incomplete = true;
                    continue;
                }
                key = MapWarpPrices.key(rank + " Mine", lines, glyphs);
            }
            if (key == null) {
                if (rank != null || MapWarpPrices.listedPrice(lines).isPresent()
                        || MapWarpPrices.blocked(lines) != MapWarp.Status.UNKNOWN) page.incomplete = true;
                continue;
            }
            var price = MapWarpPrices.listedPrice(key, lines);
            if (rank != null && price.isPresent()) verifiedRankEntry = true;
            // Two different listings for the same destination cannot establish an exact price.
            page.add(index, key, price, MapWarpPrices.blocked(lines));
        }
        if (updating) {
            previous.offers.keySet().forEach(key -> {
                visit.remove(key);
                offers.remove(key);
                timestamps.remove(key);
            });
        }
        if (!namedMenu && !verifiedRankEntry) return false;
        if (page.offers.values().stream().noneMatch(offer -> offer.status() != MapWarp.Status.UNKNOWN))
            return false;
        confirmedPage = true;
        if (newVisit) clearOffers();
        newVisit = false;
        publish(page, changedAt);
        return true;
    }

    void publish(Listings page, long now) {
        complete = false;
        visit.putAll(page.offers);
        offers.putAll(page.offers);
        page.offers.forEach((key, offer) -> {
            timestamps.put(key, now);
            if (offer.direct()) unlocked.add(key);
            else if (offer.status() == MapWarp.Status.LOCKED) unlocked.remove(key);
        });
    }

    // Capture the server stack by value so in-place lore and count changes also
    // invalidate a quote when the menu state ID has not advanced.
    static boolean changed(ItemStack prior, ItemStack current) {
        return prior == null || !ItemStack.matches(prior, current);
    }

    static int navigation(ItemStack[] items) {
        int controls = 0;
        for (var item : items) {
            if (item == null || item.isEmpty()) continue;
            String name = item.getHoverName().getString();
            var lore = item.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY);
            var lines = lore.lines().stream().map(Component::getString).toList();
            if (MapWarpPrices.navigation(name, lines, true)) controls |= 1;
            if (MapWarpPrices.navigation(name, lines, false)) controls |= 2;
        }
        return controls;
    }

    boolean settled(long now) {
        // A chest can receive the first listing and the remaining slots in separate packets.
        return confirmedPage && now - changedAt >= 150_000_000L;
    }

    java.util.Set<String> pageKeys() { return java.util.Set.copyOf(liveSlots.offers.keySet()); }

    private Listings liveSlots = new Listings();

    static final class Listings {
        private final Map<String, MapWarp.Offer> offers = new HashMap<>();
        private final Map<String, Integer> slots = new HashMap<>();

        private boolean incomplete;
        private int navigation;

        boolean complete(boolean first, int previous) {
            if (incomplete || offers.isEmpty() || (first ? previous != -1 : previous < 0)) return false;
            return offers.values().stream().noneMatch(offer -> offer.status() == MapWarp.Status.UNKNOWN);
        }

        static boolean serverSlot(Object container, Object inventory) {
            return container != inventory;
        }

        void add(int index, String key, OptionalLong price) {
            add(index, key, price, MapWarp.Status.UNKNOWN);
        }

        void add(int index, String key, OptionalLong price, MapWarp.Status blocked) {
            var offer = price.isPresent() && blocked == MapWarp.Status.UNKNOWN
                    ? new MapWarp.Offer(price, key) : new MapWarp.Offer(OptionalLong.empty(), key, blocked);
            offers.merge(key, offer, (a, b) -> new MapWarp.Offer(OptionalLong.empty(), key));
            slots.put(key, index);
        }

        MapWarp.Offer offer(String key) {
            return offers.getOrDefault(key, new MapWarp.Offer(OptionalLong.empty(), key));
        }

        int exact(String key, long expected) {
            var offer = offers.get(key);
            return expected >= 0 && offer != null && offer.direct() && offer.gems().getAsLong() == expected
                    ? slots.get(key) : -1;
        }
    }

    int slot(Minecraft client, AbstractContainerMenu menu, Component title,
             dev.jeremydevv.exilesplus.poi.WikiPoi point, long expected) {
        String key = MapWarp.key(point);
        if (key == null || expected < 0 || !inspect(client, menu, title)) return -1;
        return exact(key, expected);
    }

    int exact(String key, long expected) {
        return confirmedPage ? liveSlots.exact(key, expected) : -1;
    }

    boolean completePage(AbstractContainerMenu menu, boolean first) {
        return menu == active && menu == fullContents && confirmedPage && namedMenu
                && liveSlots.complete(first, page(menu, false));
    }

    int page(AbstractContainerMenu menu, boolean next) {
        if (menu != active || !confirmedPage) return -1;
        int result = -1;
        for (var slot : menu.slots) {
            var stack = slot.getItem();
            if (changed(items[slot.index], stack) || stack.isEmpty()) continue;
            var lore = stack.get(DataComponents.LORE);
            if (!MapWarpPrices.navigation(stack.getHoverName().getString(),
                    lore == null ? java.util.List.of() : lore.lines().stream().map(Component::getString).toList(), next)) continue;
            if (result != -1) return -2;
            result = slot.index;
        }
        return result;
    }

    private String rankLetter(Component name) {
        return name.visit((style, text) -> {
            if (style.getFont() instanceof FontDescription.Resource font) {
                if (font.id().equals(GLYPH_FONT) && text.length() == 1)
                    return Optional.ofNullable(glyphs.rank(text.charAt(0)));
                if (!font.id().equals(RANK_FONT)) return Optional.empty();
                String rank = text.strip().toLowerCase(java.util.Locale.ROOT);
                if (rank.length() == 1 && rank.charAt(0) >= 'a' && rank.charAt(0) <= 'z') return Optional.of(rank);
            }
            return Optional.empty();
        }, "", Style.EMPTY).orElse(null);
    }

    private static String currentText(Component line) {
        var text = new StringBuilder();
        line.visitWithoutResult((style, part) -> {
            if (!style.isStrikethrough()) text.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return text.toString();
    }
}
