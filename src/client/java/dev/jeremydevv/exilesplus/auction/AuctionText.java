package dev.jeremydevv.exilesplus.auction;

import java.util.Optional;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;

public final class AuctionText {
    private static final Identifier LAYOUT = Identifier.fromNamespaceAndPath("minebounds", "auction_dialog");
    private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡXʏᴢ";
    private static final Set<String> ACTIONS = Set.of("BROWSE", "MY LISTINGS", "SELL", "SEARCH", "SEARCH AND FILTER",
            "CLEAR SEARCH", "CLEAR FILTERS", "CLOSE", "CANCEL", "NEXT PAGE", "PREVIOUS PAGE", "BACK",
            "CONFIRM", "BUY", "PURCHASE", "CHEAPEST", "PRICIEST", "NEWEST", "SORT: CHEAPEST FIRST",
            "SORT: PRICIEST FIRST", "SORT: NEWEST FIRST", "SORT: OLDEST FIRST", "OLDEST");
    private static final Pattern TITLE = Pattern.compile(
        "(?i)auction\\s+house(?:\\s*(?:[-–—:|]\\s*)?(?:page\\s+\\d+(?:\\s*/\\s*\\d+)?|\\(\\d+/\\d+\\)))?");

    private AuctionText() {}

    public static boolean matches(Dialog dialog) {
        var common = dialog.common();
        if (title(common.title()) || common.externalTitle().stream().anyMatch(AuctionText::title)) return true;
        for (var row : common.body()) {
            if (row instanceof PlainMessage message && hasLayout(message.contents())) return true;
            if (row instanceof ItemBody item && item.description().stream()
                    .anyMatch(message -> hasLayout(message.contents()))) return true;
        }
        return false;
    }

    private static boolean title(Component component) {
        String name = readable(component).strip();
        return hasLayout(component) || TITLE.matcher(name).matches() || name.equalsIgnoreCase("Search the Auction House");
    }

    private static boolean hasLayout(Component component) {
        return component.visitUnbounded((style, text) -> decoration(style) && !text.isBlank()
            ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
    }

    public static boolean decoration(Style style) {
        return style.getFont() instanceof FontDescription.Resource font && LAYOUT.equals(font.id());
    }

    public static String readable(Component component) {
        var result = new StringBuilder();
        component.visitWithoutResult((style, text) -> {
            if (!decoration(style) && !(style.getFont() instanceof FontDescription.Resource font
                    && (font.id().toString().equals("nexo:shift") || font.id().toString().equals("minebounds:bp_space"))))
                result.append(text);
            return Optional.empty();
        }, Style.EMPTY);
        return result.toString();
    }

    /** For plain labels only. Server components and event payloads remain intact. */
    public static String display(Component component) {
        return display(readable(component));
    }

    public static String display(String value) {
        var result = new StringBuilder(value.length());
        value.codePoints().filter(cp -> cp != 0xfffc && Character.getType(cp) != Character.PRIVATE_USE)
                .forEach(result::appendCodePoint);
        String text = LEGACY.matcher(result).replaceAll("").strip();
        var normalized = new StringBuilder(text.length());
        boolean smallCaps = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int index = SMALL_CAPS.indexOf(c);
            smallCaps |= index >= 0 && c != 'X';
            normalized.append(index < 0 ? c : (char) ('A' + index));
        }
        if (!smallCaps) return text;
        String label = normalized.toString().toUpperCase(Locale.ROOT);
        if (!ACTIONS.contains(label)) return text;
        String[] words = label.toLowerCase(Locale.ROOT).split(" ");
        for (int i = 0; i < words.length; i++) {
            if (!words[i].equals("and")) words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
        }
        return String.join(" ", words);
    }

    public static boolean furniture(Component component) {
        if (!hasLayout(component)) return false;
        return component.visitUnbounded((style, text) -> {
            boolean interactive = style.getClickEvent() != null || style.getHoverEvent() != null
                || style.getInsertion() != null;
            boolean content = !decoration(style) && !text.isBlank();
            return interactive || content ? Optional.of(true) : Optional.empty();
        }, Style.EMPTY).isEmpty();
    }
}
