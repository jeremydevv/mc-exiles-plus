package dev.jeremydevv.exilesplus.chat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class ChatSettings {
    private final boolean muteAds;
    private final boolean showBlockedAds;
    private final Set<ChatCategory> hidden;
    private final List<String> phrases;
    private final transient List<Pattern> patterns;

    public static final int MAX_PHRASES = 32;
    public static final int MAX_PHRASE_LENGTH = 64;
    public static final ChatSettings DEFAULT = new ChatSettings(false, Set.of(), List.of());

    public ChatSettings(boolean muteAds, Set<ChatCategory> hidden, List<String> phrases) {
        this(muteAds, false, hidden, phrases);
    }

    public ChatSettings(boolean muteAds, boolean showBlockedAds, Set<ChatCategory> hidden, List<String> phrases) {
        this.showBlockedAds = showBlockedAds;
        this.muteAds = muteAds;
        this.hidden = Set.copyOf(hidden);
        var cleaned = new ArrayList<String>();
        for (String phrase : phrases) {
            String value = phrase.strip();
            if (value.isEmpty() || cleaned.stream().anyMatch(value::equalsIgnoreCase)) continue;
            if (value.length() > MAX_PHRASE_LENGTH || cleaned.size() >= MAX_PHRASES) {
                throw new IllegalArgumentException("Chat phrase limit exceeded");
            }
            cleaned.add(value);
        }
        this.phrases = List.copyOf(cleaned);
        patterns = cleaned.stream().map(ChatSettings::compile).toList();
    }

    private ChatSettings(ChatSettings previous, boolean muteAds, boolean showBlockedAds, Set<ChatCategory> hidden) {
        this.showBlockedAds = showBlockedAds;
        this.muteAds = muteAds;
        this.hidden = Set.copyOf(hidden);
        phrases = previous.phrases;
        patterns = previous.patterns;
    }

    public boolean filtering() {
        return muteAds || !hidden.isEmpty() || !phrases.isEmpty();
    }

    public boolean muteAds() { return muteAds; }
    public boolean showBlockedAds() { return showBlockedAds; }
    public List<String> phrases() { return phrases; }

    public ChatSettings toggleAds() {
        return new ChatSettings(this, !muteAds, showBlockedAds, hidden);
    }

    public ChatSettings toggleShowBlockedAds() {
        return new ChatSettings(this, muteAds, !showBlockedAds, hidden);
    }

    public boolean visible(ChatCategory category) {
        return !hidden.contains(category);
    }

    public ChatSettings toggle(ChatCategory category) {
        var next = new HashSet<>(hidden);
        if (!next.remove(category)) next.add(category);
        return new ChatSettings(this, muteAds, showBlockedAds, next);
    }

    public ChatSettings withPhrases(List<String> values) {
        return new ChatSettings(muteAds, showBlockedAds, hidden, values);
    }

    public boolean hidesPhrase(String message) {
        for (Pattern pattern : patterns) {
            if (pattern.matcher(message).find()) return true;
        }
        return false;
    }

    private static Pattern compile(String phrase) {
        String start = word(phrase.codePointAt(0)) ? "(?<!\\w)" : "";
        String end = word(phrase.codePointBefore(phrase.length())) ? "(?!\\w)" : "";
        return Pattern.compile(start + Pattern.quote(phrase) + end,
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    }

    private static boolean word(int codePoint) {
        return Character.isLetterOrDigit(codePoint) || codePoint == '_';
    }
}
