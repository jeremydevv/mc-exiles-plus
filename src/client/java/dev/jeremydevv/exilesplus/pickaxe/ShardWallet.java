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
    private boolean manualSelf;
    private String accountAlias;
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
        manualSelf = false;
        return true;
    }

    void manualRequest(String command, long now) {
        pending = false;
        String name = command.strip();
        manualSelf = name.equalsIgnoreCase("bal") || name.equalsIgnoreCase("balance");
        requested = now;
        waiting = true;
    }

    boolean receive(String text, String playerName, java.util.function.Predicate<String> possibleSelf, long now) {
        if (text.length() > 256) return false;
        var match = RESPONSE.matcher(text.strip());
        if (!match.matches() || ShardBalance.amount(match.group(2)) == null) return false;
        Amount value = ShardBalance.amount(match.group(3));
        if (value == null) return false;
        // MineBounds can use an alias. Only a timely, exclusive self-query can bind it.
        String account = match.group(1);
        boolean timely = now - requested >= 0 && now - requested < TIMEOUT;
        if (!account.equals(playerName)) {
            if (!possibleSelf.test(account)) return false;
            if (!account.equals(accountAlias)) {
                if (!timely || !manualSelf && (!pending || accountAlias != null)) return false;
                accountAlias = account;
            }
        }
        response = value;
        received = now;
        boolean hide = pending && timely;
        pending = false;
        manualSelf = false;
        waiting = false;
        return hide;
    }
}
