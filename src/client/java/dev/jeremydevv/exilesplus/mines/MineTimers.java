package dev.jeremydevv.exilesplus.mines;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.jeremydevv.exilesplus.mines.MineEvent.*;

public final class MineTimers {
    private static final long MINUTE = 60_000L;
    private static final long ELDER_WINDOW = 30 * MINUTE;
    private static final long MILLENNIUM_WINDOW = 60 * MINUTE;
    private static final long WEEK = 7 * 24 * MILLENNIUM_WINDOW;
    private static final Pattern FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]|[\\p{Cf}\\p{Co}]");
    private static final Pattern PACK_SPACING = Pattern.compile("[\\uE100-\\uE119]+");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern NEXT_OPENING = Pattern.compile(
            "^(?:millennium mine[: ]+)?(?:next opening(?: in)?|opens in|next millennium mine)[: ]+|^millennium mine[: ]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SEPARATOR = Pattern.compile(",(?: and)? | and ");
    private static final Pattern SHIFT = Pattern.compile(
            "Echo Shifted(?:!|:)? (?:to )?Echo (1[0-6]|[1-9])[.!]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern ECHO_COUNTDOWN = Pattern.compile(
            "Echo Mine[: ·-]+(?:Echo (1[0-6]|[1-9])[: ·-]+)?(?:shifts|closes) in:? (.+?)[.!]?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SHIMMER_COUNTDOWN = Pattern.compile(
            "Shimmer Mines?[: ·-]+(?:(red|blue|yellow|purple|orange|green)[: ·-]+)?closes in:? (.+?)[.!]?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNTDOWN = Pattern.compile(
            "(?:open now, )?(opens|closes) in:? (.+?)[.!]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DURATION = Pattern.compile(
            "(?:(\\d{1,2}) *d(?:ays?)? *)?(?:(\\d{1,2}) *h(?:ours?)? *)?"
                    + "(?:(\\d{1,2}) *m(?:in(?:utes?)?)? *)?(?:(\\d{1,2}) *s(?:ec(?:onds?)?)?)?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})");

    private record Observation(long at, long deadline, String label, boolean closing) {}
    private record Schedule(long start, long open, long closed) {}
    private record Display(String label, long seconds, String text) {}

    private final Map<MineEvent, Observation> observations = new EnumMap<>(MineEvent.class);
    private final Map<MineEvent, Schedule> schedules = new EnumMap<>(MineEvent.class);
    private final Map<MineEvent, Display> displays = new EnumMap<>(MineEvent.class);
    private Long millenniumOpening;

    public MineTimers() {
        for (MineEvent event : values()) {
            if (event.elder()) {
                schedules.put(event, new Schedule(event.startMs, ELDER_WINDOW, event.closedMinutes * MINUTE));
            }
        }
    }

    public void clear() {
        observations.clear();
        displays.clear();
        millenniumOpening = null;
    }

    public Long millenniumOpening() {
        return millenniumOpening;
    }

    public void restoreMillenniumOpening(long opening, long nowMs) {
        if (opening > 0 && opening > nowMs - MILLENNIUM_WINDOW && opening <= nowMs + WEEK
                && !observations.containsKey(MILLENNIUM)) {
            millenniumOpening = opening;
        }
    }

    public boolean putSchedule(MineEvent event, long startEpochMs, int openMinutes, int closedMinutes) {
        if (!event.elder() || startEpochMs <= 0 || openMinutes <= 0 || closedMinutes <= 0
                || (long) openMinutes + closedMinutes > WEEK / MINUTE) {
            return false;
        }
        schedules.put(event, new Schedule(startEpochMs, openMinutes * MINUTE, closedMinutes * MINUTE));
        return true;
    }

    public String status(MineEvent event, long nowMs) {
        if (event == DEADLANDS) {
            return display(event, "Rotation in ", ELDER_WINDOW - Math.floorMod(nowMs, ELDER_WINDOW));
        }
        Observation live = observations.get(event);
        if (live != null && nowMs < live.at) live = null;
        if (live != null && nowMs < live.deadline) {
            return display(event, live.label, live.deadline - nowMs);
        }
        if (event == MILLENNIUM && millenniumOpening != null) {
            long remaining = millenniumOpening - nowMs;
            if (remaining > 0) return display(event, "Opens in ", remaining);
            if (remaining > -MILLENNIUM_WINDOW) {
                return display(event, "May close in ≤", MILLENNIUM_WINDOW + remaining);
            }
        }
        if (!event.elder()) return "";
        Schedule schedule = schedules.get(event);
        long start = schedule.start;
        if (live != null) start = live.closing ? live.deadline - schedule.open : live.deadline;
        if (nowMs < start) return "";
        long cycle = schedule.open + schedule.closed;
        long elapsed = (nowMs - start) % cycle;
        return elapsed < schedule.open ? display(event, "Closes in ", schedule.open - elapsed)
                : display(event, "Opens in ", cycle - elapsed);
    }

    private String display(MineEvent event, String label, long remainingMs) {
        long seconds = (remainingMs + 999) / 1000;
        Display cached = displays.get(event);
        if (cached != null && cached.seconds == seconds && cached.label.equals(label)) return cached.text;
        String text = label + format(seconds);
        displays.put(event, new Display(label, seconds, text));
        return text;
    }

    private static String format(long seconds) {
        if (seconds >= 86400) {
            return "%dd %02dh %02dm".formatted(seconds / 86400, seconds / 3600 % 24, seconds / 60 % 60);
        }
        if (seconds >= 3600) return "%d:%02d:%02d".formatted(seconds / 3600, seconds / 60 % 60, seconds % 60);
        return "%d:%02d".formatted(seconds / 60, seconds % 60);
    }

    public boolean observeMessage(String message, long nowMs) {
        String text = clean(message);
        Matcher shifted = SHIFT.matcher(text);
        if (shifted.matches()) {
            return variable(ECHO, "Echo " + shifted.group(1) + " · ≤", 4 * MINUTE, 4 * MINUTE, nowMs);
        }
        for (MineEvent event : values()) {
            if (!event.elder() && event != MILLENNIUM) continue;
            String title = event.title();
            if (text.equalsIgnoreCase(title + " has opened!") || text.equalsIgnoreCase(title + " is now open!")
                    || event == MILLENNIUM && text.equalsIgnoreCase("The Millennium Mine portal is now open!")) {
                return record(event, true, event == MILLENNIUM ? MILLENNIUM_WINDOW : schedules.get(event).open, nowMs);
            }
            if (text.equalsIgnoreCase(title + " has closed!") || text.equalsIgnoreCase(title + " is now closed!")) {
                if (event.elder()) {
                    Observation prior = observations.get(event);
                    if (prior != null && prior.label.isEmpty() && nowMs >= prior.at
                            && nowMs - prior.at < schedules.get(event).closed) return true;
                    observations.put(event, new Observation(nowMs, nowMs, "", true));
                } else {
                    observations.remove(event);
                    millenniumOpening = null;
                }
                return true;
            }
            if (observeLine(event, text, nowMs)) return true;
        }
        return false;
    }

    public boolean observeItem(String name, List<String> lore, long nowMs) {
        String title = clean(name);
        if (!title.equalsIgnoreCase("Elder Mine Schedule")) {
            for (MineEvent event : values()) {
                if ((!event.elder() && event != MILLENNIUM) || !event.title().equalsIgnoreCase(title)) continue;
                for (String line : lore) {
                    String text = clean(line);
                    if (observeCountdown(event, text, nowMs) || observeLine(event, text, nowMs)) return true;
                }
            }
            return false;
        }
        boolean matched = false;
        for (String line : lore) {
            String text = clean(line);
            for (MineEvent event : values()) {
                if (event.elder() && observeLine(event, text, nowMs)) matched = true;
            }
        }
        return matched;
    }

    private static final Pattern SHIMMER_COLOR = Pattern.compile(
            "\\b(red|blue|yellow|purple|orange|green)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHARD_PRICE = Pattern.compile("\\b[0-9][0-9,]* +shards?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHIMMER_TIME = Pattern.compile(
            "(?<![\\d:])(?:\\d{1,2}:\\d{2}|(?:\\d{1,2} *m(?:in(?:utes?)?)? *)?\\d{1,2} *s(?:ec(?:onds?)?)?)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Only for a single visible Gemologist offer board, with a color, shard price and seconds. */
    public boolean observeShimmerBoard(List<String> lines, long nowMs) {
        String text = clean(String.join(" ", lines));
        if (text.length() > 200 || !SHARD_PRICE.matcher(text).find()) return false;
        Matcher colors = SHIMMER_COLOR.matcher(text);
        Matcher times = SHIMMER_TIME.matcher(text);
        if (!colors.find() || !times.find()) return false;
        String color = colors.group().toLowerCase(java.util.Locale.ROOT);
        long remaining = duration(times.group());
        if (colors.find() || times.find()) return false;
        int maximum = switch (color) {
            case "red", "blue", "yellow" -> 6;
            default -> 8;
        };
        String label = Character.toUpperCase(color.charAt(0)) + color.substring(1) + " · ";
        return variable(SHIMMER, label, remaining, maximum * MINUTE, nowMs);
    }

    /** Only for the known Wardenfall Millennium countdown sign. */
    public boolean observeMillenniumBoard(List<String> lines, long nowMs) {
        if (lines.isEmpty() || lines.size() > 4) return false;
        String text = clean(String.join(" ", lines));
        if (text.length() > 100) return false;
        if (observeLine(MILLENNIUM, text, nowMs) || observeCountdown(MILLENNIUM, text, nowMs)) return true;
        String time = NEXT_OPENING.matcher(text).replaceFirst("");
        return record(MILLENNIUM, false, duration(time), nowMs);
    }

    public boolean observeSign(List<String> lines, long nowMs) {
        String text = clean(String.join(" ", lines));
        Matcher echo = ECHO_COUNTDOWN.matcher(text);
        if (echo.matches()) {
            String label = echo.group(1) == null ? "Shifts in " : "Echo " + echo.group(1) + " · ";
            return variable(ECHO, label, duration(echo.group(2)), 4 * MINUTE, nowMs);
        }
        Matcher shimmer = SHIMMER_COUNTDOWN.matcher(text);
        if (shimmer.matches()) {
            String color = shimmer.group(1);
            String label = color == null ? "Closes in "
                    : Character.toUpperCase(color.charAt(0)) + color.substring(1).toLowerCase(java.util.Locale.ROOT) + " · ";
            int limit = color != null && color.matches("(?i)red|blue|yellow") ? 6 : 8;
            return variable(SHIMMER, label, duration(shimmer.group(2)), limit * MINUTE, nowMs);
        }
        for (MineEvent event : values()) {
            if ((event.elder() || event == MILLENNIUM) && observeLine(event, text, nowMs)) return true;
        }
        return false;
    }

    private boolean variable(MineEvent event, String label, long remaining, long limit, long nowMs) {
        if (remaining <= 0 || remaining > limit) return false;
        if (repeated(event, label, remaining, nowMs)) return true;
        observations.put(event, new Observation(nowMs, nowMs + remaining, label, true));
        return true;
    }

    private boolean repeated(MineEvent event, String label, long duration, long nowMs) {
        Observation prior = observations.get(event);
        return prior != null && nowMs >= prior.at && nowMs < prior.deadline
                && prior.label.equals(label) && prior.deadline - prior.at == duration;
    }

    private boolean observeLine(MineEvent event, String text, long nowMs) {
        String title = event.title();
        if (!text.regionMatches(true, 0, title, 0, title.length())) return false;
        String rest = text.substring(title.length()).stripLeading();
        if (rest.startsWith(":") || rest.startsWith("-") || rest.startsWith("–")) {
            rest = rest.substring(1).stripLeading();
        }
        return observeCountdown(event, rest, nowMs);
    }

    private boolean observeCountdown(MineEvent event, String text, long nowMs) {
        Matcher countdown = COUNTDOWN.matcher(text);
        if (!countdown.matches()) return false;
        return record(event, countdown.group(1).equalsIgnoreCase("closes"), duration(countdown.group(2)), nowMs);
    }

    private boolean record(MineEvent event, boolean closing, long duration, long nowMs) {
        Schedule schedule = schedules.get(event);
        long limit = event == MILLENNIUM ? (closing ? MILLENNIUM_WINDOW : WEEK)
                : (closing ? schedule.open : schedule.closed);
        if (duration <= 0 || duration > limit) return false;
        String label = closing ? (event == MILLENNIUM ? "Closes within " : "Closes in ") : "Opens in ";
        if (repeated(event, label, duration, nowMs)) return true;
        long deadline = nowMs + duration;
        if (event == MILLENNIUM) millenniumOpening = closing ? deadline - MILLENNIUM_WINDOW : deadline;
        observations.put(event, new Observation(nowMs, deadline, label, closing));
        return true;
    }

    private static long duration(String text) {
        if (text.length() > 80) return 0;
        Matcher units = DURATION.matcher(SEPARATOR.matcher(text).replaceAll(" "));
        Matcher clock = CLOCK.matcher(text);
        if (clock.matches()) {
            int minutes = value(clock, 2);
            int seconds = value(clock, 3);
            if (minutes >= 60 || seconds >= 60 || text.startsWith(":")) return 0;
            return ((value(clock, 1) * 60L + minutes) * 60 + seconds) * 1000;
        }
        if (!units.matches()) return 0;
        int days = value(units, 1);
        int hours = value(units, 2);
        int minutes = value(units, 3);
        int seconds = value(units, 4);
        if (days > 7 || days > 0 && hours >= 24 || minutes >= 60 || seconds >= 60) return 0;
        return (((days * 24L + hours) * 60 + minutes) * 60 + seconds) * 1000;
    }

    private static int value(Matcher matcher, int index) {
        return matcher.group(index) == null ? 0 : Integer.parseInt(matcher.group(index));
    }

    private static String clean(String text) {
        String cleaned = FORMATTING.matcher(PACK_SPACING.matcher(text).replaceAll(" "))
                .replaceAll("").replace('’', '\'').strip();
        var normalized = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            int ascii = SMALL_CAPS.indexOf(c);
            normalized.append(ascii < 0 ? c : (char) ('a' + ascii));
        }
        return SPACES.matcher(normalized).replaceAll(" ");
    }
}
