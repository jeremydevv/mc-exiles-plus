package dev.jeremydevv.exilesplus.pickaxe;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class PickaxeReader {
    public record Enchantment(String name, int level, int bonus, int mutation) {
        public Enchantment(String name, int level, int bonus) {
            this(name, level, bonus, 0);
        }

        public Enchantment(String name, int level) {
            this(name, level, 0);
        }
    }

    // The icon is a detached copy for rendering only.
    public record Snapshot(String name, boolean held, ItemStack icon, List<Enchantment> enchantments,
                           boolean lorePresent, String catalogName) {}

    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Pattern FORMAT = Pattern.compile("§[0-9a-fk-orx]?|[\\p{Cf}\\p{Co}\\p{Cc}]", Pattern.CASE_INSENSITIVE);
    private static final Pattern PACK_SPACING = Pattern.compile("[\\uE100-\\uE119]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern ENCHANTMENT = Pattern.compile(
            "^[•▪»►➤◆★✦*+\\-\\s]*(.+?)(?:[:\\s]+(?:(?:level|lvl?\\.?)\\s*)?(\\d{1,3}|[ivxlc]+)(?:\\s*\\(\\+(\\d{1,3})\\))?)?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MUTATION = Pattern.compile(
            "(?:^|[\\s(\\[])mut(?:ation|\\.)\\s*[:#]?\\s*([1-5])(?:[)\\]]|\\s|$)");
    private static final List<String> ONES = List.of("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX");
    private static final List<String> TENS = List.of("", "X", "XX", "XXX", "XL", "L", "LX", "LXX", "LXXX", "XC");

    private Optional<Snapshot> cached = Optional.empty();

    public void reset() {
        cached = Optional.empty();
    }

    public Optional<Snapshot> read(Minecraft client) {
        if (client.player != null) {
            var held = client.player.getMainHandItem();
            if (isPickaxe(held)) return snapshot(held, true);
            var inventory = client.player.getInventory();
            var offhand = inventory.getItem(Inventory.SLOT_OFFHAND);
            if (isPickaxe(offhand)) return snapshot(offhand, true);
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                var stack = inventory.getItem(slot);
                if (isPickaxe(stack)) return snapshot(stack, false);
            }
        }
        reset();
        return cached;
    }

    private static boolean isPickaxe(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(holder -> holder.is(ItemTags.PICKAXES))) return true;
        var model = stack.get(DataComponents.ITEM_MODEL);
        if (model != null && (model.getNamespace().equals("nexo") || model.getNamespace().equals("shaderfx"))
                && model.getPath().endsWith("_pickaxe")) return true;
        if (!stack.has(DataComponents.CUSTOM_NAME) && !stack.has(DataComponents.ITEM_NAME)) return false;
        return !catalogName(model, stack.getHoverName().getString()).isEmpty();
    }

    static String catalogName(Identifier model, String displayName) {
        if (model != null && (model.getNamespace().equals("nexo") || model.getNamespace().equals("shaderfx"))) {
            for (String name : PickaxeCatalog.pickaxes()) {
                String key = name.toLowerCase(Locale.ROOT) + "_pickaxe";
                String path = model.getPath();
                if (path.equals(key) || path.endsWith("_" + key) || path.endsWith("/" + key)) return name;
            }
        }
        String normalized = plain(displayName).replaceAll("^[^a-z]+|[^a-z]+$", "");
        for (String pickaxe : PickaxeCatalog.pickaxes()) {
            if (normalized.equalsIgnoreCase(pickaxe + " Pickaxe")) return pickaxe;
        }
        return "";
    }

    private static String clean(String text) {
        String spaced = PACK_SPACING.matcher(text).replaceAll(" ");
        String value = FORMAT.matcher(Normalizer.normalize(spaced, Normalizer.Form.NFKC)).replaceAll("");
        return SPACES.matcher(value).replaceAll(" ").strip();
    }

    private static String plain(String text) {
        String value = clean(text).toLowerCase(Locale.ROOT);
        var result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int index = SMALL_CAPS.indexOf(c);
            result.append(index < 0 ? c : (char) ('a' + index));
        }
        return result.toString();
    }

    static String title(String hover, String item, String tier) {
        String name = clean(hover);
        String normalized = plain(name);
        if (name.chars().anyMatch(Character::isLetterOrDigit)
                && !normalized.matches("(?:pickaxe|item|name|placeholder|unknown|null|none|air|(?:item|block)\\..*|[a-z_]+:[a-z_/]+)")) {
            return name;
        }
        if (!tier.isEmpty()) return tier + " Pickaxe";
        String fallback = clean(item);
        return fallback.chars().anyMatch(Character::isLetter) && !fallback.matches("(?i)(?:item|block)\\..*|placeholder|unknown|null|none|air")
                ? fallback : "Pickaxe";
    }

    private Optional<Snapshot> snapshot(ItemStack stack, boolean held) {
        if (cached.isPresent() && cached.get().held() == held
                && ItemStack.isSameItemSameComponents(stack, cached.get().icon())) return cached;
        var lore = stack.get(DataComponents.LORE);
        var lines = lore == null ? List.<String>of() : lore.lines().stream().map(Component::getString).toList();
        String hover = stack.getHoverName().getString();
        String tier = catalogName(stack.get(DataComponents.ITEM_MODEL), hover);
        for (String line : lines) {
            if (!tier.isEmpty()) break;
            tier = catalogName(null, line);
        }
        var enchantments = lore == null ? new LinkedHashMap<String, Enchantment>() : parseComponents(lore.lines());
        var tooltip = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (!tooltip.hideTooltip() && tooltip.shows(DataComponents.ENCHANTMENTS)) {
            boolean exiles = !tier.isEmpty() || !enchantments.isEmpty();
            for (var entry : stack.getEnchantments().entrySet()) {
                String name = clean(entry.getKey().value().description().getString());
                if (exiles && PickaxeCatalog.enchantments().stream().noneMatch(name::equalsIgnoreCase)) continue;
                String key = name.toLowerCase(Locale.ROOT);
                var previous = enchantments.get(key);
                if (previous == null || previous.level() == 0) {
                    enchantments.put(key, new Enchantment(name, entry.getIntValue(), 0, previous == null ? 0 : previous.mutation()));
                }
            }
        }
        String name = title(hover, stack.getItemName().getString(), tier);
        cached = Optional.of(new Snapshot(name, held, stack.copy(), List.copyOf(enchantments.values()),
                !lines.isEmpty(), tier));
        return cached;
    }

    static LinkedHashMap<String, Enchantment> parseComponents(List<Component> lines) {
        return parseLore(lines.stream().map(PickaxeReader::loreText).toList());
    }

    // These five server-pack fonts reuse the same private glyphs for animation frames.
    // The font identifies the rank. The spacing glyph E006 carries no rank.
    private static String loreText(Component line) {
        var text = new StringBuilder();
        line.visitWithoutResult((style, span) -> {
            if (style.getFont() instanceof FontDescription.Resource font
                    && font.id().getNamespace().equals("nexo")
                    && span.chars().anyMatch(c -> c >= 0xe000 && c <= 0xe005)) {
                String path = font.id().getPath();
                if (path.matches("gifs/mutation_level_[1-5]")) {
                    text.append(" [Mutation ").append(path.charAt(path.length() - 1)).append("] ");
                }
            }
            text.append(span);
            return Optional.empty();
        }, Style.EMPTY);
        return text.toString();
    }

    static LinkedHashMap<String, Enchantment> parseLore(List<String> lines) {
        var result = new LinkedHashMap<String, Enchantment>();
        for (String line : lines) {
            String text = plain(line);
            var marker = MUTATION.matcher(text);
            int mutation = 0;
            if (marker.find()) {
                mutation = Integer.parseInt(marker.group(1));
                text = marker.replaceFirst(" ").strip();
            }
            var match = ENCHANTMENT.matcher(text);
            if (!match.matches()) continue;
            for (String name : PickaxeCatalog.enchantments()) {
                if (!name.equalsIgnoreCase(match.group(1))) continue;
                int level = level(match.group(2));
                if (level >= 0) {
                    String key = name.toLowerCase(Locale.ROOT);
                    var previous = result.get(key);
                    int bonus = match.group(3) == null ? 0 : Integer.parseInt(match.group(3));
                    if (previous != null) {
                        if (mutation == 0) mutation = previous.mutation();
                        if (previous.level() > 0) {
                            level = previous.level();
                            bonus = previous.bonus();
                        }
                    }
                    result.put(key, new Enchantment(name, level, bonus, mutation));
                }
                break;
            }
        }
        return result;
    }

    private static int level(String value) {
        if (value == null) return 0;
        if (Character.isDigit(value.charAt(0))) {
            int number = Integer.parseInt(value);
            return number >= 1 && number <= 100 ? number : -1;
        }
        String roman = value.toUpperCase(Locale.ROOT);
        if (roman.equals("C")) return 100;
        for (int number = 1; number < 100; number++) {
            if (roman.equals(TENS.get(number / 10) + ONES.get(number % 10))) return number;
        }
        return -1;
    }
}
