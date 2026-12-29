package dev.jeremydevv.exilesplus.items;

import com.google.gson.JsonParser;
import dev.jeremydevv.exilesplus.guide.PoiIcon;
import dev.jeremydevv.exilesplus.guide.PoiImages;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

public final class ItemGuideStyle {
    private static final int PINK = 0xff79bf;
    static final Pattern RANGE = Pattern.compile("\\b([A-Z]) *[-–] *([A-Z])\\b");
    private static final Pattern GEMS = Pattern.compile("([0-9,]+(?:[-–][0-9,]+)?) Gems\\b");
    private static final Identifier RANK = Identifier.fromNamespaceAndPath("minebounds", "letter_rank");
    private static final Identifier GLYPHS = Identifier.fromNamespaceAndPath("nexo", "glyphs");
    private static final Map<String, String> icons = new HashMap<>();
    private static final Identifier FALLBACK = Identifier.fromNamespaceAndPath("exiles_plus", "item_guide");
    private static final Map<String, Identifier> portraits = new HashMap<>();
    private static final Pattern VALUE = Pattern.compile("[+−-]?\\d[\\d,.]*(?:%|[sm]\\b)?");

    private ItemGuideStyle() {}

    static void linkIcon(GuiGraphicsExtractor g, Font font, String path, int x, int y, int size) {
        String route = path.split("#", 2)[0];
        var item = route.startsWith("/wiki/items/") ? ItemCatalog.find(route.substring("/wiki/items/".length())) : null;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y).scale(size / 16f);
            if (item != null) {
                ItemIcons.draw(g, item, 0, 0);
                return;
            }
            String slug = route.substring(route.lastIndexOf('/') + 1);
            if (route.startsWith("/wiki/npcs/")) {
                Identifier portrait = portraits.get(normalize(slug));
                if (portrait == null) portrait = portraits.get(normalize(ItemCatalog.topicName(route)));
                if (portrait == null) {
                    String role = ItemCatalog.topicSubtitle(route).split("·", 2)[0];
                    portrait = portraits.get(normalize(role));
                }
                if (portrait != null) {
                    g.blit(GuiPipeline.TEXTURED, portrait, 0, 0, 0, 0, 16, 16, 16, 16);
                    return;
                }
            }
            if (route.startsWith("/wiki/mobs/") || route.startsWith("/wiki/bosses/")) {
                String topic = ItemCatalog.topicName(route);
                if (!topic.isEmpty() && PoiImages.drawPortrait(g, topic, 0, 0)) return;
                StringBuilder name = new StringBuilder();
                for (String word : slug.split("[_-]+")) {
                    if (word.isEmpty()) continue;
                    if (!name.isEmpty()) name.append(' ');
                    name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
                }
                if (PoiImages.drawPortrait(g, name.toString(), 0, 0)) return;
            }
            pose.scale(2f);
            PoiIcon symbol = PoiIcon.PIN;
            if (route.startsWith("/wiki/npcs/")) symbol = PoiIcon.NPC;
            else if (route.startsWith("/wiki/mobs/")) symbol = PoiIcon.HOSTILE;
            else if (route.startsWith("/wiki/bosses/")) symbol = PoiIcon.BOSS;
            else if (route.startsWith("/wiki/pets/")) symbol = PoiIcon.SAFE;
            symbol.draw(g, font, "", 0, 0);
        } finally {
            pose.popMatrix();
        }
    }

    private static String normalize(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    static MutableComponent rarity(ItemCatalog.Entry entry) {
        return Component.literal(entry.rarity()).withColor(ItemIcons.color(entry));
    }

    static MutableComponent mine(String name) {
        String letter = name.matches("[A-Z]") ? name : ItemCatalog.mineLetter(name);
        if (letter.isEmpty()) return Component.literal(name).withColor(MINT);
        var badge = Component.empty().append(badge(letter));
        if (!name.equals(letter)) badge.append(Component.literal(" " + name).withColor(SILVER));
        return badge;
    }

    static MutableComponent fact(String text) {
        if (text.startsWith("Collector:") || text.startsWith("Rogue Banker:")) {
            int colon = text.indexOf(':');
            String label = text.substring(0, colon);
            return Component.empty().append(icon(normalize(label), "$"))
                    .append(Component.literal(" " + label + ": ").withColor(GOLD))
                    .append(icon("gem", "♦"))
                    .append(Component.literal(" " + text.substring(colon + 1).strip()).withColor(PINK));
        }
        var range = RANGE.matcher(text);
        if (range.find()) {
            return Component.literal(text.substring(0, range.start())).withColor(SILVER)
                    .append(badge(range.group(1))).append("–").append(badge(range.group(2)))
                    .append(Component.literal(text.substring(range.end())).withColor(SILVER));
        }
        var price = GEMS.matcher(text);
        if (price.find()) {
            return Component.literal(text.substring(0, price.start())).withColor(SILVER)
                    .append(icon("gem", "♦"))
                    .append(Component.literal(" " + price.group()).withColor(PINK))
                    .append(Component.literal(text.substring(price.end())).withColor(SILVER));
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("consumed") || lower.contains("deathbound") || lower.contains("untradeable")
                || lower.contains("unsellable") || lower.startsWith("req.")) {
            return Component.literal(text).withColor(CORAL);
        }
        if (text.startsWith("→")) return Component.literal(text).withColor(GOLD);
        int label = lower.contains("durability") ? MINT : SILVER;
        int value = lower.contains("cooldown") || lower.contains("range") ? BLUE : MINT;
        var line = Component.empty().withColor(label);
        var numbers = VALUE.matcher(text);
        int start = 0;
        while (numbers.find()) {
            if (start < numbers.start()) line.append(text.substring(start, numbers.start()));
            line.append(Component.literal(numbers.group()).withColor(value));
            start = numbers.end();
        }
        if (start < text.length()) line.append(text.substring(start));
        return line;
    }

    private static MutableComponent badge(String letter) {
        String rank = icons.get("rank:" + letter);
        if (rank != null) return glyph(rank, RANK);
        return icon(letter, letter);
    }

    private static MutableComponent icon(String key, String fallback) {
        String symbol = icons.get(key);
        return symbol == null ? glyph(fallback, FALLBACK) : glyph(symbol, GLYPHS);
    }

    private static MutableComponent glyph(String symbol, Identifier font) {
        return Component.literal(symbol).withStyle(style -> style.withFont(new FontDescription.Resource(font))
                .withColor(WHITE));
    }

    // Read only font metadata, once per resource reload. The server pack supplies the artwork.
    public static void reload(ResourceManager resources) {
        icons.clear();
        portraits.clear();
        String prefix = "textures/luxdialogues/npc_box_portrait_";
        for (var id : resources.listResources("textures/luxdialogues", id -> id.getNamespace().equals("luxdialogues")
                && id.getPath().startsWith(prefix) && id.getPath().endsWith(".png")).keySet()) {
            String path = id.getPath();
            portraits.put(path.substring(prefix.length(), path.length() - 4), id);
        }
        readFont(resources, GLYPHS);
        readFont(resources, RANK);
    }

    private static void readFont(ResourceManager resources, Identifier font) {
        for (var resource : resources.getResourceStack(font.withPath("font/" + font.getPath() + ".json"))) {
            try (var reader = resource.openAsReader()) {
                var providers = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("providers");
                for (var element : providers) {
                    var provider = element.getAsJsonObject();
                    if (!provider.has("file") || !provider.has("chars")) continue;
                    String file = provider.get("file").getAsString();
                    var chars = new StringBuilder();
                    for (var row : provider.getAsJsonArray("chars")) chars.append(row.getAsString());
                    if (font.equals(RANK) && file.startsWith("minebounds:font/letter_rank_font")) {
                        for (int i = 0; i < chars.length(); i++) {
                            char symbol = chars.charAt(i);
                            if ((symbol >= 'a' && symbol <= 'z') || (symbol >= 'A' && symbol <= 'Z')) {
                                icons.put("rank:" + Character.toUpperCase(symbol), String.valueOf(symbol));
                            }
                        }
                    } else if (file.equals("minebounds:ranks/prison_ranks.png") && chars.length() == 26) {
                        for (int i = 0; i < 26; i++) {
                            icons.put(String.valueOf((char) ('A' + i)), String.valueOf(chars.charAt(i)));
                        }
                    } else if (chars.codePointCount(0, chars.length()) == 1) {
                        String name = file.substring(file.lastIndexOf('/') + 1);
                        if (name.matches("(?:scoreboard[-_])?gems?\\.png")) icons.put("gem", chars.toString());
                        if (name.equals("collector.png") || name.equals("npc_box_portrait_collector.png")) {
                            icons.put("collector", chars.toString());
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // A malformed optional font must not prevent the guide from opening.
            }
        }
    }
}
