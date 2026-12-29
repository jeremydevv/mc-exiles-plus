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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The most recent prices the server listed at this position, across visited warp-menu pages. */
final class MapWarpMenu {
    private static final Identifier RANK_FONT = Identifier.fromNamespaceAndPath("minebounds", "letter_rank");
    private static final Identifier GLYPH_FONT = Identifier.fromNamespaceAndPath("nexo", "glyphs");
    private static final Identifier GLYPH_TABLE = Identifier.fromNamespaceAndPath("nexo", "font/glyphs.json");
    private MapWarpPrices.Glyphs glyphs = MapWarpPrices.Glyphs.EMPTY;
    private final Map<String, MapWarp.Offer> offers = new HashMap<>();
    private boolean complete;
    private net.minecraft.world.inventory.AbstractContainerMenu fullGrid;
    private java.util.Set<String> blankMines = java.util.Set.of();

    void contents(net.minecraft.world.inventory.AbstractContainerMenu menu, int size) {
        fullGrid = menu instanceof net.minecraft.world.inventory.ChestMenu && size == 81 && menu.slots.size() == size
                ? menu : null;
        if (screen != null && screen.getMenu() == menu) revision = -1;
    }
    private ClientLevel level;
    private net.minecraft.client.player.LocalPlayer owner;
    private Vec3 origin;
    private AbstractContainerScreen<?> screen;
    private boolean namedMenu, confirmedPage, newVisit;
    private boolean refreshing;
    private int revision = -1;
    private long changedAt;
    private ItemStack[] items = new ItemStack[0];

    MapWarp.Offer offer(String key) {
        var offer = offers.get(key);
        if (offer != null) return offer;
        var status = blankMines.contains(key) && settled(System.nanoTime()) ? MapWarp.Status.LOCKED
                : complete ? MapWarp.Status.NOT_LISTED : MapWarp.Status.UNKNOWN;
        return new MapWarp.Offer(OptionalLong.empty(), key, status);
    }

    void completeVisit() { complete = true; }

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
        blankMines = java.util.Set.of();
        complete = false;
    }

    void clear() {
        clearOffers();
        refreshing = false;
        fullGrid = null;
        level = null;
        owner = null;
        origin = null;
        screen = null;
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
        // Keep the quoted price visible while the map is open, even if the player is settling.
        // A warp click requests a fresh listing and checks the exact amount before spending.
        if (!(client.gui.screen() instanceof WikiScreen) && origin != null && !origin.equals(player.position())) {
            clearOffers();
            origin = null;
            confirmedPage = false;
        }
        var current = client.gui.screen() instanceof AbstractContainerScreen<?> container
                && container.getMenu() == player.containerMenu && container.getMenu() != player.inventoryMenu
                ? container : null;
        if (current == null) {
            if (screen != null) items = new ItemStack[0];
            screen = null;
            return;
        }
        refreshing = false;
        observe(client, current, false);
    }

    void beginRefresh() {
        clear();
        refreshing = true;
    }

    boolean inspect(Minecraft client, AbstractContainerScreen<?> view) {
        if (client.player == null || client.level == null) return false;
        if (level == null) {
            level = client.level;
            owner = client.player;
        }
        if (level != client.level || owner != client.player) return false;
        if (client.player.containerMenu != view.getMenu()) return false;
        observe(client, view, false);
        return confirmedPage && screen == view && origin != null;
    }

    private void observe(Minecraft client, AbstractContainerScreen<?> current, boolean force) {
        var player = client.player;
        if (!refreshing && origin != null && !origin.equals(player.position())) {
            clearOffers();
            origin = null;
            confirmedPage = false;
        }
        boolean opened = current != screen;
        if (opened) {
            newVisit = !refreshing && (screen == null || !confirmedPage);
            confirmedPage = false;
            screen = current;
            namedMenu = glyphs.menu(current.getTitle().getString());
            if (origin == null) origin = player.position();
            revision = -1;
            items = new ItemStack[current.getMenu().slots.size()];
        }
        // If the server moves the player while the container stays open, its old prices no longer apply.
        if (origin == null) return;
        var menu = current.getMenu();
        boolean changed = opened || revision != menu.getStateId();
        for (var slot : menu.slots) {
            if (!Listings.serverSlot(slot.container, player.getInventory())) continue;
            var stack = slot.getItem();
            if (changed(items[slot.index], stack)) {
                items[slot.index] = stack.copy();
                changed = true;
            }
        }
        if (!changed && !force) return;
        // Preserve other visited pages when turning a page, but retire stale prices
        // when a listing disappears from the same page during an incremental update.
        int controls = navigation(items);
        if (changed && !opened && confirmedPage && liveSlots.navigation == controls && controls != 3) {
            liveSlots.offers.keySet().forEach(offers::remove);
            complete = false;
        }
        if (changed) {
            changedAt = System.nanoTime();
            if ("mines".equals(glyphs.background(current.getTitle().getString()))) {
                blankMines = java.util.Set.of();
                offers.keySet().removeIf(key -> key.length() == 1);
                complete = false;
            }
        }
        revision = menu.getStateId();
        if (!namedMenu && !hasRankIcon()) {
            confirmedPage = false;
            return;
        }
        if (newVisit && namedMenu(current.getTitle().getString())) clearOffers();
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
        if (!confirmedPage) {
            if (!namedMenu && !verifiedRankEntry) return;
            if (page.offers.values().stream().noneMatch(offer -> offer.status() != MapWarp.Status.UNKNOWN)) return;
            confirmedPage = true;
            if (newVisit) clearOffers();
            newVisit = false;
        }
        if ("mines".equals(glyphs.background(current.getTitle().getString()))) {
            blankMines = page.lockedMines(menu == fullGrid && items.length == 81, occupiedRanks(items));
        }
        offers.putAll(page.offers);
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

    static int occupiedRanks(ItemStack[] items) {
        if (items.length < 35) return -1;
        ItemStack border = items[0];
        int occupied = 0;
        for (int i = 0; i < 26; i++) {
            var stack = items[9 + i];
            if (stack == null) return -1;
            if (!stack.isEmpty() && !blankCell(stack, border)) occupied |= 1 << i;
        }
        return occupied;
    }

    private static boolean blankCell(ItemStack stack, ItemStack border) {
        // The server fills unused cells with the same invisible paper as the menu border.
        if (border == null || !stack.is(net.minecraft.world.item.Items.PAPER)
                || stack.getCount() != 1 || border.getCount() != 1
                || !ItemStack.isSameItemSameComponents(stack, border)
                || !stack.getHoverName().getString().isBlank()) return false;
        var lore = stack.get(DataComponents.LORE);
        var model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return (lore == null || lore.lines().isEmpty()) && model != null
                && model.floats().equals(java.util.List.of(1011f));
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

        // The mine background reserves slots 9–34 for A–Z. Only a complete
        // server snapshot with every occupied cell accounted for can prove a gap.
        java.util.Set<String> lockedMines(boolean full, int occupied) {
            if (!full || incomplete || occupied == 0) return java.util.Set.of();
            int matched = 0;
            for (var entry : offers.entrySet()) {
                String key = entry.getKey();
                if (key.length() != 1) {
                    if (!key.equals("spawn") || slots.get(key) != 4) return java.util.Set.of();
                    continue;
                }
                int index = key.charAt(0) - 'a';
                if (index < 0 || index >= 26 || slots.get(key) != 9 + index
                        || entry.getValue().status() == MapWarp.Status.UNKNOWN) return java.util.Set.of();
                matched |= 1 << index;
            }
            if (occupied != matched) return java.util.Set.of();
            var missing = new java.util.HashSet<String>();
            for (int i = 0; i < 26; i++)
                if ((matched & (1 << i)) == 0) missing.add(String.valueOf((char) ('a' + i)));
            return java.util.Set.copyOf(missing);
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

    int slot(Minecraft client, AbstractContainerScreen<?> view,
             dev.jeremydevv.exilesplus.poi.WikiPoi point, long expected) {
        String key = MapWarp.key(point);
        if (key == null || expected < 0 || !inspect(client, view)) return -1;
        observe(client, view, true);
        return confirmedPage ? liveSlots.exact(key, expected) : -1;
    }

    boolean completePage(AbstractContainerScreen<?> view, boolean first) {
        return confirmedPage && namedMenu(view.getTitle().getString())
                && liveSlots.complete(first, page(view, false));
    }

    int page(AbstractContainerScreen<?> view, boolean next) {
        if (view != screen || !confirmedPage) return -1;
        int result = -1;
        for (var slot : view.getMenu().slots) {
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

    // A GUI background can be encoded as ordinary letters in a custom title font.
    // In that case require the pack's actual rank icon as well as the verified warp lore.
    private boolean hasRankIcon() {
        for (var stack : items) {
            if (stack != null && !stack.isEmpty() && stack.has(DataComponents.LORE)
                    && rankLetter(stack.getHoverName()) != null) return true;
        }
        return false;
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
