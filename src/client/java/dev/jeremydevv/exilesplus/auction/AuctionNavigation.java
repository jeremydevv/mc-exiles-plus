package dev.jeremydevv.exilesplus.auction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;

/** Resolve a page request exclusively from this dialog's pagination controls. */
final class AuctionNavigation {
    private static final Pattern NUMBER = Pattern.compile("(?i)(?:go to )?page ([1-9][0-9]{0,7})");
    record Link(int page, ClickEvent.Custom action) {}

    static boolean numbered(String label) { return NUMBER.matcher(label).matches(); }

    static Optional<Link> link(AuctionCanvas board, int current, int goal) {
        var byPage = new HashMap<Integer, ClickEvent.Custom>();
        var byAction = new HashMap<ClickEvent.Custom, Integer>();
        var ambiguous = new HashSet<Integer>();
        for (var entry : board.pagination()) {
            if (!(entry.click() instanceof ClickEvent.Custom action)
                    || !action.id().toString().equals("paper:click_callback") || action.payload().isEmpty()) continue;
            String label = AuctionText.display(entry.title());
            if (entry.hover() instanceof HoverEvent.ShowText hint)
                label = AuctionText.display(hint.value().getString().lines().findFirst().orElse(""));
            int page;
            if (label.equalsIgnoreCase("Next Page")) page = current + 1;
            else if (label.equalsIgnoreCase("Previous Page")) page = current - 1;
            else {
                var number = NUMBER.matcher(label);
                if (!number.matches()) continue;
                page = Integer.parseInt(number.group(1));
            }
            var prior = byPage.putIfAbsent(page, action);
            if (prior != null && !prior.equals(action)) ambiguous.add(page);
            Integer other = byAction.putIfAbsent(action, page);
            if (other != null && other != page) {
                ambiguous.add(other);
                ambiguous.add(page);
            }
        }
        Link best = null;
        int direction = Integer.compare(goal, current);
        for (var entry : byPage.entrySet()) {
            int page = entry.getKey();
            if (page == current || ambiguous.contains(page) || Integer.compare(page, current) != direction
                    || Integer.compare(goal, page) == -direction) continue;
            if (best == null || Math.abs(goal - page) < Math.abs(goal - best.page()))
                best = new Link(page, entry.getValue());
        }
        return Optional.ofNullable(best);
    }
}
