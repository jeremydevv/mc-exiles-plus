package dev.jeremydevv.exilesplus.pickaxe;

import dev.jeremydevv.exilesplus.SidebarRows;
import dev.jeremydevv.exilesplus.mixin.BossHealthOverlayAccess;
import dev.jeremydevv.exilesplus.mixin.PlayerTabOverlayAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Session-local observations. Neither deltas nor prices are a wallet balance. */
public final class ShardBalance {
    public enum Status { MAX, UNKNOWN, AVAILABLE, UNAVAILABLE }
    public record Upgrade(long cost, Status status, int affordable, long total, long missing,
                          int maxAffordable, long maxTotal) {
        public Upgrade(long cost, Status status, int affordable, long total, long missing) {
            this(cost, status, affordable, total, missing, affordable, total);
        }
        public long next() { return cost; }
        public int count() { return affordable; }
    }

    record Amount(String display, long low, long high) {}
    public record Reading(String display, long low, long high, long observedAt, boolean live, boolean fresh) {
        public boolean exact() { return low == high; }
    }
    private record Currencies(Amount gems, Amount shards) {}
    static final String NUMBER = "((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,18})(?:\\.[0-9]{1,3})?[KMBT]?)";
    private static final Pattern CURRENCY_FONT = Pattern.compile("hud_text_plain_h6_am[0-9]+");
    private static final Pattern HUD_NUMBER = Pattern.compile(NUMBER, Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL = Pattern.compile(
            "^(?:(?:your |current )?shards(?: balance)?|shard balance|balance \\(shards\\))\\s*[:=]?\\s*" + NUMBER + "$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GEM_LABEL = Pattern.compile(
            "^(?:(?:your |current )?gems(?: balance)?|gem balance|balance \\(gems\\))\\s*[:=]?\\s*" + NUMBER + "$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GEM_GLYPH = Pattern.compile(
            "^(?:#\\s*" + NUMBER + "|" + NUMBER + "\\s*#)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern GLYPH = Pattern.compile(
            "^(?:@\\s*" + NUMBER + "|" + NUMBER + "\\s*@)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CURRENCIES = Pattern.compile(
            "^(?:[#~]\\s*" + NUMBER + "\\s*)?@\\s*" + NUMBER + "\\s*(?:[#~]\\s*" + NUMBER + ")?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REVERSED = Pattern.compile(
            "^(?:" + NUMBER + "\\s*[#~]\\s*)?" + NUMBER + "\\s*@\\s*(?:" + NUMBER + "\\s*[#~])?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EMBEDDED_STRIP = Pattern.compile(
            "#\\s*" + NUMBER + "\\s*@\\s*" + NUMBER + "\\s*~\\s*" + NUMBER, Pattern.CASE_INSENSITIVE);
    private static final Pattern EMBEDDED_REVERSED = Pattern.compile(
            NUMBER + "\\s*#\\s*" + NUMBER + "\\s*@\\s*" + NUMBER + "\\s*~", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECORATION = Pattern.compile("§[0-9a-fk-orx]|[\\p{Cf}\\p{Co}]", Pattern.CASE_INSENSITIVE);
    private final Map<PickaxeReader.Enchantment, Upgrade> quotes = new HashMap<>();
    private Amount amount;
    private ShardWallet wallet = new ShardWallet();
    private Amount live;
    private Amount lastMenu;
    private long observedAt;
    private boolean lastWasHud;
    private Reading gems;
    private Amount lastGems;
    private long gemsAt;
    private boolean gemsLive;
    private long updatedAt;
    private long shardChangedAt, gemChangedAt;
    private boolean refinedShards;
    private boolean listHeld;
    private int ticksUntilPoll;

    public Reading gems() { return gems; }
    public Reading shards() {
        if (amount == null) return null;
        long at = lastMenu == null || refinedShards ? wallet.receivedAt() : observedAt;
        return new Reading(amount.display(), amount.low(), amount.high(), at, live != null && !refinedShards,
                updatedAt - at < ShardWallet.FRESHNESS);
    }

    public String display() { return amount == null ? null : amount.display(); }
    public boolean exact() { return amount != null && amount.low() == amount.high(); }

    public void reset() {
        wallet = new ShardWallet();
        listHeld = false;
        ticksUntilPoll = 0;
        clearReadings();
    }

    /** Poll immediately on a new List Players press, even between passive samples. */
    public boolean tick(Minecraft client, boolean listDown, boolean equipped) {
        boolean pressed = listDown && !listHeld;
        listHeld = listDown;
        if (!pressed && --ticksUntilPoll > 0) return false;
        ticksUntilPoll = 5;
        poll(client);
        return demand(pressed, equipped, System.nanoTime());
    }

    boolean demand(boolean pressed, boolean equipped, long now) {
        return pressed ? requestOnTab(now) : equipped && request(now);
    }

    public void clearReadings() {
        live = null;
        refinedShards = false;
        amount = null;
        lastMenu = null;
        gems = null;
        lastGems = null;
        gemsLive = false;
        quotes.clear();
    }

    public boolean request(long now) {
        if (live != null) return false;
        useLastMenu(now);
        return (lastMenu == null || lastWasHud) && wallet.request(now);
    }

    public boolean requestOnTab(long now) {
        if (live == null) useLastMenu(now);
        else updateVisibleShards(now);
        refreshGems(now);
        Reading current = shards();
        if (current != null && current.fresh() && current.exact()
                && gems != null && gems.fresh() && gems.exact()) return false;
        return wallet.request(now);
    }

    public boolean refreshing(long now) {
        return wallet.refreshing(now);
    }

    public void manualRequest(String command, long now) {
        wallet.manualRequest(command, now);
    }

    public boolean receive(Component message, String playerName,
                           java.util.function.Predicate<String> possibleSelf, long now) {
        boolean hide = wallet.receive(message.getString(), playerName, possibleSelf, now);
        if (live == null) useLastMenu(now);
        else updateVisibleShards(now);
        refreshGems(now);
        return hide;
    }

    public void poll(Minecraft client) {
        if (client.player == null || client.level == null) {
            reset();
            return;
        }
        long now = System.nanoTime();
        var overlay = (BossHealthOverlayAccess) client.gui.hud.getBossOverlay();
        var hud = new Observations();
        for (var bar : overlay.exilesPlus$events().values()) hud.add(parseCurrencies(bar.getName()));
        if (listHeld) {
            var tab = (PlayerTabOverlayAccess) client.gui.hud.getTabList();
            var fields = tabFields(tab.exilesPlus$header(), tab.exilesPlus$footer());
            hud.shards = refineFromTab(hud.shards, fields.shards);
            hud.gems = refineFromTab(hud.gems, fields.gems);
        }
        var sidebar = new Observations();
        if (hud.shards == null || hud.gems == null) {
            SidebarRows.visit(client.level.getScoreboard(), client.player.getScoreboardName(), sidebar::addSidebar);
        }
        var menu = new Observations();
        if ((hud.shards == null && sidebar.shards == null || hud.gems == null && sidebar.gems == null)
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() == client.player.containerMenu && screen.getMenu() != client.player.inventoryMenu) {
            menuBalances(screen, client, menu);
        }
        Amount shown = hud.shards != null ? hud.shards : sidebar.shards;
        if (shown != null) observeHud(shown, now);
        else observeMenu(menu.shards, now);
        observeGems(hud.gems != null ? hud.gems : sidebar.gems != null ? sidebar.gems : menu.gems, now);
    }

    static Amount refineFromTab(Amount hud, Amount tab) {
        if (hud == null) return tab;
        if (!exact(hud) && tab != null && tab.low() >= hud.low() && tab.high() <= hud.high()) return tab;
        return hud;
    }

    static Observations tabFields(Component header, Component footer) {
        var fields = new Observations();
        fields.addTab(header);
        fields.addTab(footer);
        return fields;
    }

    static final class Observations {
        Amount gems, shards;
        private boolean ambiguousGems, ambiguousShards;

        void addTab(Component part) {
            if (part == null || part.getString().length() > 4096) return;
            for (String line : part.getString().split("\\R")) {
                String text = DECORATION.matcher(line).replaceAll("").strip();
                if (text.regionMatches(true, 0, "Your ", 0, 5)) add(parseCurrencies(Component.literal(text)));
            }
        }

        void addSidebar(Component label, Component value) {
            var fields = parseCurrencies(label);
            if (fields == null && !value.getString().isBlank())
                fields = parseCurrencies(label.copy().append(" ").append(value));
            add(fields);
        }

        void add(Currencies values) {
            if (values == null) return;
            if (values.gems() != null) {
                ambiguousGems |= gems != null && !gems.equals(values.gems());
                gems = ambiguousGems ? null : values.gems();
            }
            if (values.shards() != null) {
                ambiguousShards |= shards != null && !shards.equals(values.shards());
                shards = ambiguousShards ? null : values.shards();
            }
        }
    }

    void observeHud(Amount found, long now) {
        observeMenu(found, now);
        if (found != null) lastWasHud = true;
    }

    void observeMenu(Amount found, long now) {
        updatedAt = now;
        live = found;
        if (found != null) {
            if (!found.equals(lastMenu)) shardChangedAt = now;
            lastMenu = found;
            lastWasHud = false;
            observedAt = now;
            updateVisibleShards(now);
        } else {
            useLastMenu(now);
        }
    }

    private void useLastMenu(long now) {
        updatedAt = now;
        live = null;
        refinedShards = false;
        Amount found = wallet.recent(now);
        if (lastMenu != null && now - observedAt < ShardWallet.FRESHNESS
                && (found == null || wallet.olderThan(observedAt))) {
            found = new Amount("Last: " + lastMenu.display(), lastMenu.low(), lastMenu.high());
        } else {
            lastMenu = null;
        }
        update(found);
    }

    void observeGems(Amount found, long now) {
        gemsLive = found != null;
        if (gemsLive) {
            if (!found.equals(lastGems)) gemChangedAt = now;
            lastGems = found;
            gemsAt = now;
        }
        refreshGems(now);
    }

    private void refreshGems(long now) {
        Amount found = lastGems;
        long at = gemsAt;
        boolean refined = gemsLive && refines(found, wallet.gems(), gemChangedAt, now);
        if (refined) {
            found = wallet.gems();
            at = wallet.receivedAt();
        }
        if (!gemsLive && (found == null || now - at >= ShardWallet.FRESHNESS
                || wallet.gems() != null && !wallet.olderThan(at))) {
            lastGems = null;
            found = wallet.gems();
            at = wallet.receivedAt();
        }
        if (found == null || now - at >= ShardWallet.RETENTION) {
            gems = null;
            return;
        }
        boolean fresh = now - at < ShardWallet.FRESHNESS;
        boolean last = !fresh || !gemsLive && lastGems != null;
        gems = new Reading((last ? "Last: " : "") + found.display(), found.low(), found.high(), at, gemsLive && !refined, fresh);
    }

    private static boolean exact(Amount value) { return value.low() == value.high(); }

    private boolean refines(Amount visible, Amount response, long changedAt, long now) {
        return response != null && !exact(visible) && exact(response)
                && !wallet.olderThan(changedAt) && now - wallet.receivedAt() < ShardWallet.FRESHNESS
                && response.low() >= visible.low() && response.high() <= visible.high();
    }

    private void updateVisibleShards(long now) {
        updatedAt = now;
        refinedShards = refines(live, wallet.shards(), shardChangedAt, now);
        update(refinedShards ? wallet.shards() : live);
    }

    private void menuBalances(AbstractContainerScreen<?> screen, Minecraft client, Observations menu) {
        for (var slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory() || !slot.hasItem()) continue;
            var lore = slot.getItem().get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                String text = DECORATION.matcher(line.getString()).replaceAll("").strip();
                String label = text.toLowerCase(Locale.ROOT);
                if (!label.startsWith("your ")) continue;
                var shards = LABEL.matcher(text);
                var gems = GEM_LABEL.matcher(text);
                if (shards.matches()) menu.add(new Currencies(null, amount(shards.group(1))));
                if (gems.matches()) menu.add(new Currencies(amount(gems.group(1)), null));
            }
        }
    }

    private void update(Amount found) {
        if (java.util.Objects.equals(amount, found)) return;
        amount = found;
        quotes.clear();
    }

    void observe(Component line) {
        clearReadings();
        var values = parseCurrencies(line);
        observeMenu(values == null ? null : values.shards(), 0);
        observeGems(values == null ? null : values.gems(), 0);
    }

    static Amount parse(Component line) {
        var values = parseCurrencies(line);
        return values == null ? null : values.shards();
    }

    private static Currencies parseCurrencies(Component line) {
        String raw = line.getString();
        if (raw.length() > 4096) return null;
        if (raw.indexOf('\uefcd') >= 0) return currencyBar(line);
        if (raw.indexOf('@') >= 0 || raw.indexOf('#') >= 0 || raw.indexOf('~') >= 0
                || !(raw.indexOf('\ue903') >= 0 || raw.indexOf('ꑝ') >= 0
                || raw.indexOf('\ue904') >= 0 || raw.indexOf('ꑛ') >= 0
                || raw.toLowerCase(Locale.ROOT).contains("gem") || raw.toLowerCase(Locale.ROOT).contains("shard"))) return null;
        var normalized = new StringBuilder();
        line.visitWithoutResult((style, span) -> {
            if (style.getFont() instanceof FontDescription.Resource font) {
                var id = font.id();
                if (id.getNamespace().equals("minebounds") && id.getPath().startsWith("hud_text_")) {
                    span = span.replace('\ue903', '@').replace('\ue904', '#').replace('\ue905', '~');
                } else if (id.getNamespace().equals("nexo") && id.getPath().equals("glyphs")) {
                    span = span.replace('ꑝ', '@').replace('ꑛ', '#');
                }
            }
            normalized.append(span);
            return Optional.empty();
        }, Style.EMPTY);
        String text = DECORATION.matcher(normalized).replaceAll("").strip();
        var match = LABEL.matcher(text);
        if (match.matches()) return new Currencies(null, amount(match.group(1)));
        match = GEM_LABEL.matcher(text);
        if (match.matches()) return new Currencies(amount(match.group(1)), null);
        match = GLYPH.matcher(text);
        if (match.matches()) return new Currencies(null, amount(match.group(1) == null ? match.group(2) : match.group(1)));
        match = GEM_GLYPH.matcher(text);
        if (match.matches()) return new Currencies(amount(match.group(1) == null ? match.group(2) : match.group(1)), null);
        if (text.indexOf('#') < 0 && text.indexOf('~') < 0) return null;
        if (text.indexOf('#') != text.lastIndexOf('#') || text.indexOf('@') != text.lastIndexOf('@')) return null;
        match = CURRENCIES.matcher(text);
        if (!match.matches()) match = REVERSED.matcher(text);
        if (match.matches()) {
            String gems = text.indexOf('#') < 0 ? null
                    : text.indexOf('#') < text.indexOf('@') ? match.group(1) : match.group(3);
            return new Currencies(gems == null ? null : amount(gems), amount(match.group(2)));
        }
        var forward = EMBEDDED_STRIP.matcher(text);
        var reverse = EMBEDDED_REVERSED.matcher(text);
        Currencies first = forward.find() ? new Currencies(amount(forward.group(1)), amount(forward.group(2))) : null;
        Currencies second = reverse.find() ? new Currencies(amount(reverse.group(1)), amount(reverse.group(2))) : null;
        if (first != null && second != null && !first.equals(second)) return null;
        return first != null ? first : second;
    }

    // The boss HUD draws all three icons in one texture. The following three
    // numeric runs are gems, shards and Minebucks, separated by HUD advances.
    private static Currencies currencyBar(Component line) {
        var row = new StringBuilder();
        line.visitWithoutResult((style, span) -> {
            if (style.getFont() instanceof FontDescription.Resource font
                    && font.id().getNamespace().equals("minebounds")) {
                switch (font.id().getPath()) {
                    case "hud_glyphs_6" -> {
                        if (span.indexOf('\uefcd') >= 0) row.append('@');
                        else row.append('!');
                    }
                    case "hud" -> row.append(' ');
                    default -> {
                        if (CURRENCY_FONT.matcher(font.id().getPath()).matches()) row.append(span);
                        else row.append('!');
                    }
                }
            } else row.append('!');
            return Optional.empty();
        }, Style.EMPTY);
        int start = row.indexOf("@");
        if (start < 0 || row.lastIndexOf("@") != start) return null;
        int end = row.indexOf("!", start);
        String fields = DECORATION.matcher(row.substring(start + 1, end < 0 ? row.length() : end))
                .replaceAll("").strip();
        String[] values = fields.split("\\s+");
        if (values.length != 3) return null;
        for (String value : values) {
            if (!HUD_NUMBER.matcher(value).matches()) return null;
        }
        return new Currencies(amount(values[0]), amount(values[1]));
    }

    static Amount amount(String value) {
        String digits = value.replace(",", "").toUpperCase(Locale.ROOT);
        int exponent = switch (digits.charAt(digits.length() - 1)) {
            case 'K' -> 3;
            case 'M' -> 6;
            case 'B' -> 9;
            case 'T' -> 12;
            default -> 0;
        };
        try {
            if (exponent == 0) {
                long count = Long.parseLong(digits);
                return new Amount(value, count, count);
            }
            var number = new BigDecimal(digits.substring(0, digits.length() - 1));
            long rounded = number.scaleByPowerOfTen(exponent).longValueExact();
            long unit = BigDecimal.ONE.scaleByPowerOfTen(exponent - number.scale()).longValueExact();
            // The server may round or truncate. Only quote an exact count when both bounds agree.
            if (unit == 1) return new Amount(value, rounded, rounded);
            return new Amount(value, Math.max(0, rounded - unit / 2), Math.addExact(rounded, unit - 1));
        } catch (ArithmeticException | NumberFormatException ignored) {
            return null;
        }
    }

    public Upgrade upgrade(PickaxeReader.Enchantment enchant) {
        return quotes.computeIfAbsent(enchant, this::quote);
    }

    private Upgrade quote(PickaxeReader.Enchantment enchant) {
        int cost = EnchantCosts.next(enchant.name(), enchant.level(), enchant.mutation());
        if (cost == 0) return new Upgrade(0, Status.MAX, 0, 0, 0);
        if (cost < 0 || amount == null) return new Upgrade(cost, Status.UNKNOWN, -1, -1, -1);
        if (amount.high() < cost) {
            return new Upgrade(cost, Status.UNAVAILABLE, 0, 0, exact() ? cost - amount.low() : -1);
        }
        var quote = EnchantCosts.quote(enchant.name(), enchant.level(), enchant.mutation(), amount.low());
        var upper = exact() ? quote : EnchantCosts.quote(enchant.name(), enchant.level(), enchant.mutation(), amount.high());
        boolean available = amount.low() >= cost;
        return new Upgrade(cost, available ? Status.AVAILABLE : Status.UNKNOWN, quote.count(), quote.total(),
                available ? 0 : -1, upper.count(), upper.total());
    }
}
