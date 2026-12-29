package dev.jeremydevv.exilesplus.pickaxe;

import dev.jeremydevv.exilesplus.mixin.BossHealthOverlayAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;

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
    static final String NUMBER = "((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,18})(?:\\.[0-9]{1,3})?[KMBT]?)";
    private static final Pattern CURRENCY_FONT = Pattern.compile("hud_text_plain_h6_am[0-9]+");
    private static final Pattern HUD_NUMBER = Pattern.compile(NUMBER, Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL = Pattern.compile(
            "^(?:(?:your |current )?shards(?: balance)?|shard balance|balance \\(shards\\))\\s*[:=]?\\s*" + NUMBER + "$",
            Pattern.CASE_INSENSITIVE);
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

    public String display() { return amount == null ? null : amount.display(); }
    public boolean exact() { return amount != null && amount.low() == amount.high(); }

    public void reset() {
        wallet = new ShardWallet();
        clearReadings();
    }

    public void clearReadings() {
        live = null;
        amount = null;
        lastMenu = null;
        quotes.clear();
    }

    public boolean request(long now) {
        if (live != null) return false;
        useLastMenu(now);
        return (lastMenu == null || lastWasHud) && wallet.request(now);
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
        return hide;
    }

    public void poll(Minecraft client) {
        if (client.player == null || client.level == null) {
            reset();
            return;
        }
        var overlay = (BossHealthOverlayAccess) client.gui.hud.getBossOverlay();
        Amount found = null;
        for (var bar : overlay.exilesPlus$events().values()) {
            Amount next = parse(bar.getName());
            if (next == null) continue;
            if (found != null && !found.equals(next)) {
                clearReadings();
                useLastMenu(System.nanoTime());
                return;
            }
            found = next;
        }
        if (found == null) {
            var board = client.level.getScoreboard();
            var sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
            if (sidebar != null) {
                for (var row : board.listPlayerScores(sidebar)) {
                    if (row.isHidden()) continue;
                    var text = PlayerTeam.formatNameForTeam(board.getPlayerTeam(row.owner()), row.ownerName());
                    Amount next = parse(text);
                    if (next == null && text.getString().strip().matches("(?i)shards:?")) {
                        next = parse(text.copy().append(" ").append(row.formatValue(sidebar.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT))));
                    }
                    if (next == null) continue;
                    if (found != null && !found.equals(next)) {
                        clearReadings();
                        useLastMenu(System.nanoTime());
                        return;
                    }
                    found = next;
                }
            }
        }
        if (found != null) {
            observeHud(found, System.nanoTime());
            return;
        }
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() != client.player.inventoryMenu) {
            observeMenu(menuBalance(screen, client), System.nanoTime());
        } else {
            useLastMenu(System.nanoTime());
        }
    }

    void observeHud(Amount found, long now) {
        observeMenu(found, now);
        if (found != null) lastWasHud = true;
    }

    void observeMenu(Amount found, long now) {
        live = found;
        if (found != null) {
            lastMenu = found;
            lastWasHud = false;
            observedAt = now;
            update(found);
        } else {
            useLastMenu(now);
        }
    }

    private void useLastMenu(long now) {
        live = null;
        Amount found = wallet.recent(now);
        if (lastMenu != null && now - observedAt < ShardWallet.FRESHNESS
                && (found == null || wallet.olderThan(observedAt))) {
            found = new Amount("Last: " + lastMenu.display(), lastMenu.low(), lastMenu.high());
        } else {
            lastMenu = null;
        }
        update(found);
    }

    private Amount menuBalance(AbstractContainerScreen<?> screen, Minecraft client) {
        Amount found = null;
        for (var slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory() || !slot.hasItem()) continue;
            var lore = slot.getItem().get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                String text = line.getString();
                String label = DECORATION.matcher(text).replaceAll("").strip().toLowerCase(Locale.ROOT);
                if (!label.startsWith("your shards") && !label.startsWith("current shards")
                        && !label.startsWith("shard balance") && !label.startsWith("shards balance") && !label.startsWith("balance (shards)")) continue;
                Amount next = parse(line);
                if (next == null) continue;
                if (found != null && !found.equals(next)) {
                    clearReadings();
                    return null;
                }
                found = next;
            }
        }
        return found;
    }

    private void update(Amount found) {
        if (java.util.Objects.equals(amount, found)) return;
        amount = found;
        quotes.clear();
    }

    void observe(Component line) {
        live = parse(line);
        update(live);
    }

    static Amount parse(Component line) {
        String raw = line.getString();
        if (raw.length() > 4096) return null;
        if (raw.indexOf('\uefcd') >= 0) return currencyBar(line);
        if (raw.indexOf('@') >= 0 || raw.indexOf('#') >= 0 || raw.indexOf('~') >= 0
                || !(raw.indexOf('\ue903') >= 0 || raw.indexOf('ꑝ') >= 0
                || raw.toLowerCase(Locale.ROOT).contains("shard"))) return null;
        var normalized = new StringBuilder();
        line.visitWithoutResult((style, span) -> {
            if (style.getFont() instanceof FontDescription.Resource font) {
                var id = font.id();
                if (id.getNamespace().equals("minebounds") && id.getPath().startsWith("hud_text_")) {
                    span = span.replace('\ue903', '@').replace('\ue904', '#').replace('\ue905', '~');
                } else if (id.getNamespace().equals("nexo") && id.getPath().equals("glyphs")) {
                    span = span.replace('ꑝ', '@');
                }
            }
            normalized.append(span);
            return Optional.empty();
        }, Style.EMPTY);
        String text = DECORATION.matcher(normalized).replaceAll("").strip();
        var match = LABEL.matcher(text);
        if (match.matches()) return amount(match.group(1));
        match = GLYPH.matcher(text);
        if (match.matches()) return amount(match.group(1) == null ? match.group(2) : match.group(1));
        if (text.indexOf('#') < 0 && text.indexOf('~') < 0) return null;
        match = CURRENCIES.matcher(text);
        if (match.matches()) return amount(match.group(2));
        match = REVERSED.matcher(text);
        if (match.matches()) return amount(match.group(2));
        var forward = EMBEDDED_STRIP.matcher(text);
        var reverse = EMBEDDED_REVERSED.matcher(text);
        String first = forward.find() ? forward.group(2) : null;
        String second = reverse.find() ? reverse.group(2) : null;
        if (first != null && second != null && !first.equals(second)) return null;
        return first != null ? amount(first) : second != null ? amount(second) : null;
    }

    // The boss HUD draws all three icons in one texture. The following three
    // numeric runs are gems, shards and Minebucks, separated by HUD advances.
    private static Amount currencyBar(Component line) {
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
        return amount(values[1]);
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
