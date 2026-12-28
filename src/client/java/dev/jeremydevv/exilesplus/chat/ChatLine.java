package dev.jeremydevv.exilesplus.chat;

import java.util.regex.Pattern;

/** MineBounds sends both player conversations and game notices in system chat packets. */
public record ChatLine(ChatCategory category, String body) {
    private static final Pattern FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]");
    // Player heads flatten to a bracketed label in Component.getString(). Ranks and
    // nicknames can carry resource-pack glyphs. The message body may itself contain colons.
    private static final String NAME = "[\\p{L}\\p{N}_.\\p{Co}]{1,128}";
    private static final String HEAD = "\\[[^\\[\\]:<>\\r\\n]{1,96}\\]\\h+";
    private static final Pattern PUBLIC_PREFIX = Pattern.compile(
            "^[^:\\[\\]<>\\r\\n]{0,160}" + HEAD + NAME + ":\\h*");
    private static final Pattern PRIVATE_PREFIX = Pattern.compile(
            "(?i)^<\\h*(?:me\\h*»\\h*(?:" + HEAD + ")?" + NAME
                    + "|(?:" + HEAD + ")?" + NAME + "\\h*»\\h*me)\\h*>\\h*");
    private static final Pattern VANILLA_PREFIX = Pattern.compile("^<\\.?[a-zA-Z0-9_]{1,16}>\\h+");
    private static final Pattern PROGRESS = Pattern.compile(
            "(?i)(?:[^:\\r\\n]{1,240} reached (?:.{1,32} )?prestige [0-9,]+"
                    + "|you are now .{1,40} level [0-9,]+|you ranked up to .{1,48})[!.]?");
    private static final Pattern STORE = Pattern.compile(
            "(?is)\\bbought\\h+[^\\r\\n]{1,160}\\s+from\\h+(?:https?://)?(?:www\\.)?minebounds\\.com/shop\\b");

    public static ChatLine fromGame(String text) {
        String clean = stripFormatting(text).strip();
        var direct = PRIVATE_PREFIX.matcher(clean);
        if (direct.lookingAt()) return new ChatLine(ChatCategory.PRIVATE, clean.substring(direct.end()));
        var publicChat = PUBLIC_PREFIX.matcher(clean);
        if (publicChat.lookingAt()) return new ChatLine(ChatCategory.PUBLIC, clean.substring(publicChat.end()));
        var vanilla = VANILLA_PREFIX.matcher(clean);
        if (vanilla.lookingAt()) return new ChatLine(ChatCategory.PUBLIC, clean.substring(vanilla.end()));
        if (PROGRESS.matcher(clean).matches()) return new ChatLine(ChatCategory.PROGRESS, clean);
        if (STORE.matcher(clean).find()) return new ChatLine(ChatCategory.STORE, clean);
        return new ChatLine(ChatCategory.SERVER, clean);
    }

    static String stripFormatting(String text) {
        return text.indexOf('§') < 0 ? text : FORMATTING.matcher(text).replaceAll("");
    }

    public enum Visibility { SHOW, HIDE, BLOCKED_AD }

    public Visibility visibility(ChatSettings settings) {
        if (!settings.visible(category)) return Visibility.HIDE;
        if (category != ChatCategory.PUBLIC && category != ChatCategory.PRIVATE) return Visibility.SHOW;
        if (settings.hidesPhrase(body)) return Visibility.HIDE;
        return category == ChatCategory.PUBLIC && settings.muteAds() && AdDetector.isAd(body)
                ? Visibility.BLOCKED_AD : Visibility.SHOW;
    }

    public boolean visible(ChatSettings settings) {
        return visibility(settings) == Visibility.SHOW;
    }
}
