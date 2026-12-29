package dev.jeremydevv.exilesplus.pickaxe;

import dev.jeremydevv.exilesplus.pickaxe.ShardBalance.Amount;

import java.util.regex.Pattern;

/** Tracks one background request and the last confirmed account response. */
final class ShardWallet {
    static final long TIMEOUT = 5_000_000_000L;
    static final long FRESHNESS = 30_000_000_000L;
    static final long BACKOFF = 60_000_000_000L;
    static final long REFRESH = FRESHNESS - TIMEOUT;
    static final long RETENTION = FRESHNESS + BACKOFF;
    private static final Pattern COMMAND = Pattern.compile(
            "(?i)^/?(?:[a-z0-9_.-]+:)?(?:bal|balance|money|wallet)(?:\\s+.*)?$");
    private static final Pattern RESPONSE = Pattern.compile(
            "Balances \\(([A-Za-z0-9_]{1,16})\\)\\n• ꑛ" + ShardBalance.NUMBER
                    + "\\n• ꑝ" + ShardBalance.NUMBER);

    private Amount response;
    private Amount gems;
    private long received;
    private long requested;
    private boolean pending;
    private boolean manualSelf;
    private boolean targeted;
    private long manualAt;
    private long targetedAt;
    private String accountAlias;
    private boolean waiting;

    boolean olderThan(long observedAt) {
        return received - observedAt < 0;
    }

    long receivedAt() { return received; }
    Amount shards() { return response; }
    Amount gems() { return gems; }

    Amount recent(long now) {
        if (response == null) return null;
        long age = now - received;
        if (age >= RETENTION) {
            response = null;
            gems = null;
            return null;
        }
        return age < FRESHNESS ? response
                : new Amount("Last: " + response.display(), response.low(), response.high());
    }

    boolean refreshing(long now) {
        return pending && now - requested >= 0 && now - requested < TIMEOUT
                || manualSelf && now - manualAt >= 0 && now - manualAt < TIMEOUT;
    }

    // A targeted reply may arrive after the normal self-query timeout, and its
    // header can differ from the requested name. Do not guess who owns it.
    private boolean quarantined(long now) {
        return targeted && now - targetedAt < BACKOFF;
    }

    boolean request(long now) {
        if (response != null && now - received < REFRESH) return false;
        if (quarantined(now) || manualSelf && now - manualAt < TIMEOUT) return false;
        if (waiting && now - requested < BACKOFF) return false;
        requested = now;
        waiting = true;
        pending = true;
        manualSelf = false;
        targeted = false;
        return true;
    }

    void manualRequest(String command, long now) {
        String name = command.strip();
        if (!COMMAND.matcher(name).matches()) {
            // A server alias may overlap an outstanding request. Preserve the original
            // retry schedule, but leave the reply visible and do not learn a new alias.
            pending = false;
            manualSelf = false;
            return;
        }
        boolean self = name.equalsIgnoreCase("bal") || name.equalsIgnoreCase("balance")
                || name.equalsIgnoreCase("/bal") || name.equalsIgnoreCase("/balance");
        if (!self) {
            targeted = true;
            targetedAt = now;
        }
        manualSelf = self && !quarantined(now);
        manualAt = now;
        pending = false;
    }

    boolean receive(String text, String playerName, java.util.function.Predicate<String> possibleSelf, long now) {
        if (text.length() > 256) return false;
        var match = RESPONSE.matcher(text.strip());
        if (!match.matches()) return false;
        Amount gemValue = ShardBalance.amount(match.group(2));
        Amount value = ShardBalance.amount(match.group(3));
        if (gemValue == null || value == null) return false;
        // MineBounds can use an alias. Only a timely, exclusive self-query can bind it.
        String account = match.group(1);
        boolean timely = pending && now - requested >= 0 && now - requested < TIMEOUT;
        boolean selfQuery = manualSelf && now - manualAt >= 0 && now - manualAt < TIMEOUT;
        if (!account.equals(playerName)) {
            if (!possibleSelf.test(account)) return false;
            if (!account.equals(accountAlias)) {
                if (accountAlias != null || quarantined(now) || !selfQuery && !timely) return false;
                accountAlias = account;
            }
        }
        response = value;
        gems = gemValue;
        received = now;
        pending = false;
        manualSelf = false;
        waiting = false;
        return timely;
    }
}
