package dev.jeremydevv.exilesplus.pickaxe;

import dev.jeremydevv.exilesplus.pickaxe.ShardBalance.Amount;

import java.util.regex.Pattern;

/** Tracks one background request and the last confirmed account response. */
final class ShardWallet {
    static final long TIMEOUT = 5_000_000_000L;
    static final long FRESHNESS = 30_000_000_000L;
    static final long BACKOFF = 60_000_000_000L;
    private static final Pattern RESPONSE = Pattern.compile(
            "Balances \\(([A-Za-z0-9_]{1,16})\\)\\n• ꑛ" + ShardBalance.NUMBER
                    + "\\n• ꑝ" + ShardBalance.NUMBER);

    private Amount response;
    private long received;
    private long requested;
    private boolean pending;
    private boolean waiting;

    boolean olderThan(long observedAt) {
        return received - observedAt < 0;
    }

    Amount recent(long now) {
        if (response != null && now - received >= FRESHNESS) response = null;
        return response;
    }

    boolean request(long now) {
        if (waiting && now - requested < BACKOFF) return false;
        requested = now;
        waiting = true;
        pending = true;
        return true;
    }

    void manualRequest(long now) {
        pending = false;
        requested = now;
        waiting = true;
    }

    boolean receive(String text, String playerName, long now) {
        if (text.length() > 256) return false;
        var match = RESPONSE.matcher(text.strip());
        if (!match.matches() || !match.group(1).equals(playerName)
                || ShardBalance.amount(match.group(2)) == null) return false;
        Amount value = ShardBalance.amount(match.group(3));
        if (value == null) return false;
        response = value;
        received = now;
        boolean hide = pending && now - requested >= 0 && now - requested < TIMEOUT;
        pending = false;
        waiting = false;
        return hide;
    }
}
