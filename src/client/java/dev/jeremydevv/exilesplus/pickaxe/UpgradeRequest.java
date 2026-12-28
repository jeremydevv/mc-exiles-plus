package dev.jeremydevv.exilesplus.pickaxe;

import net.minecraft.network.chat.ClickEvent;

/** One action from the current server page. Advance only on a matching new page. */
record UpgradeRequest(EnchantLoadout.Socket target, boolean max, Reply reply, ClickEvent click) {
    enum Reply { OPTIONS, MODIFY, DETAIL, RESULT, FINISHED }

    static UpgradeRequest start(EnchantLoadout page, EnchantLoadout.Socket target, boolean max) {
        if (target.level() >= 100) return null;
        if (page.detail(target)) return new UpgradeRequest(target, max, Reply.RESULT, page.buy(target));
        if (page.selected(target)) {
            if (page.action("upgrades") != null)
                return new UpgradeRequest(target, max, Reply.DETAIL, page.action("upgrades"));
            if (page.action("modify") != null)
                return new UpgradeRequest(target, max, Reply.MODIFY, page.action("modify"));
        }
        return new UpgradeRequest(target, max, Reply.OPTIONS, target.click());
    }

    UpgradeRequest next(EnchantLoadout page) {
        var current = page.find(target);
        if (current == null) return null;
        if (reply == Reply.RESULT) {
            // A rejection redraws the same level with the server's reason in the title.
            if (current.level() != target.level() + 1) return null;
            if (max && current.level() < 100) return start(page, current, true);
            return page.detail(current) ? new UpgradeRequest(current, max, Reply.FINISHED, page.back()) : null;
        }
        if (current.level() != target.level()) return null;
        return switch (reply) {
            case OPTIONS -> page.selected(current) ? new UpgradeRequest(current, max, Reply.MODIFY, page.action("modify")) : null;
            case MODIFY -> page.selected(current) ? new UpgradeRequest(current, max, Reply.DETAIL, page.action("upgrades")) : null;
            case DETAIL -> new UpgradeRequest(current, max, Reply.RESULT, page.buy(current));
            default -> null;
        };
    }
}
