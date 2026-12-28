package dev.jeremydevv.exilesplus.pickaxe;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.world.item.ItemStackTemplate;

/** The socket strip, popover labels and detail card on one server-issued loadout page. */
final class EnchantLoadout {
    static final Identifier MODEL = Identifier.fromNamespaceAndPath("minebounds", "enchant_loadout_top");
    private static final Identifier FONT = Identifier.fromNamespaceAndPath("minebounds", "loadout");
    private static final Identifier CALLBACK = Identifier.fromNamespaceAndPath("paper", "click_callback");
    private static final Pattern LEVEL = Pattern.compile("current level: (\\d{1,3})(?: .*|$)");
    record Socket(int index, String name, int level, ClickEvent click) {}

    final Map<ClickEvent, Socket> sockets = new HashMap<>();
    final Map<ClickEvent, ItemStackTemplate> hints = new HashMap<>();
    private final Map<String, Set<ClickEvent>> actions = new HashMap<>();
    private final Set<String> labels = new HashSet<>();
    private final List<String> data;
    private final Set<ClickEvent> upgradeButtons = new HashSet<>();
    private final Set<ClickEvent> backButtons = new HashSet<>();

    EnchantLoadout(ItemBody body) {
        var model = body.item().get(DataComponents.CUSTOM_MODEL_DATA);
        data = model == null ? List.of() : model.strings();
        body.description().ifPresent(message -> message.contents().visitWithoutResult((style, text) -> {
            read(style, text);
            return Optional.empty();
        }, Style.EMPTY));
    }

    private void read(Style style, String text) {
        if (text.isEmpty()) return;
        var label = PickaxeReader.plain(text);
        if (!label.isBlank()) labels.add(label.replace("'", "").replace("’", ""));
        if (!(style.getClickEvent() instanceof ClickEvent.Custom click) || !click.id().equals(CALLBACK)) return;
        if (label.equals("modify") || label.equals("upgrades"))
            actions.computeIfAbsent(label, unused -> new HashSet<>()).add(click);
        if (!(style.getFont() instanceof FontDescription.Resource font) || !FONT.equals(font.id()) || text.length() != 1) return;
        int glyph = text.charAt(0);
        if (glyph >= 0xe150 && glyph <= 0xe158) backButtons.add(click);
        if (glyph >= 0xe160 && glyph <= 0xe168) upgradeButtons.add(click);
        if (glyph < 0xe130 || glyph > 0xe138 || !(style.getHoverEvent() instanceof HoverEvent.ShowItem hover)) return;
        var stack = hover.item().create();
        var name = PickaxeReader.plain(stack.getHoverName().getString()).replace("'", "").replace("’", "");
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return;
        for (int i = 0; i < Math.min(8, data.size()); i++) {
            String id = data.get(i);
            if (id.isEmpty() || !name.endsWith(" " + id.replace('_', ' '))) continue;
            for (var line : lore.lines()) {
                var match = LEVEL.matcher(PickaxeReader.plain(line.getString()));
                if (!match.matches()) continue;
                int level = Integer.parseInt(match.group(1));
                if (level < 1 || level > 100) return;
                sockets.put(click, new Socket(i, id, level, click));
                if (level < 100) hints.put(click, hover.item());
                return;
            }
        }
    }

    Component decorate(Component source) {
        var style = source.getStyle();
        boolean customTooltip = hints.containsKey(style.getClickEvent());
        var copy = source.plainCopy().setStyle(customTooltip ? style.withHoverEvent(null) : style);
        for (var child : source.getSiblings()) copy.append(decorate(child));
        return copy;
    }

    Socket find(Socket target) {
        for (var s : sockets.values())
            if (s.index == target.index && s.name.equals(target.name)) return s;
        return null;
    }

    boolean selected(Socket s) {
        return data.size() >= 2 && data.get(data.size() - 2).equals("s" + s.index);
    }

    boolean detail(Socket s) {
        return labels.contains(s.name.replace('_', ' ')) && labels.contains(s.level + " / 100");
    }

    ClickEvent action(String name) { return only(actions.get(name)); }
    ClickEvent buy(Socket s) {
        return detail(s) && labels.contains("upgrade") && labels.contains("level " + s.level + " → " + (s.level + 1))
                ? only(upgradeButtons) : null;
    }
    ClickEvent back() { return only(backButtons); }
    private static ClickEvent only(Set<ClickEvent> events) {
        return events != null && events.size() == 1 ? events.iterator().next() : null;
    }
}
