package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.util.HashSet;
import java.util.Set;

/** A selected stop stays put while the player walks. Only a claim or an explicit skip changes it. */
public final class CollectibleJourney {
    public enum Result { IDLE, WAITING, NEXT, FINISHED, SKIPPED_ALL }

    private final Collectibles book;
    private final Set<String> skipped = new HashSet<>();
    private Region region = Region.ALL;
    private CollectibleKind kind;
    private WikiPoi target;

    public CollectibleJourney(Collectibles book) { this.book = book; }
    public boolean active() { return target != null; }
    public WikiPoi target() { return target; }
    public Region region() { return region; }
    public CollectibleKind kind() { return kind; }
    public int skipped() { return skipped.size(); }

    public void stop() {
        skipped.clear();
        kind = null;
        target = null;
    }

    public boolean start(Region scope, double x, double y, double z) {
        return start(scope, null, x, y, z);
    }

    public boolean start(Region scope, CollectibleKind type, double x, double y, double z) {
        if (!book.ready() || type != null && !scope.includes(type.region)) return false;
        var first = closest(scope, type, Set.of(), x, y, z);
        if (first == null) return false;
        skipped.clear();
        region = scope;
        kind = type;
        target = first;
        return true;
    }

    public Result advance(boolean skip, double x, double y, double z) {
        if (!active()) return Result.IDLE;
        if (!book.found(target.id())) {
            if (!skip) return Result.WAITING;
            skipped.add(target.id());
        }
        skipped.removeIf(book::found);
        target = closest(region, kind, skipped, x, y, z);
        if (target != null) return Result.NEXT;
        boolean left = !skipped.isEmpty();
        stop();
        return left ? Result.SKIPPED_ALL : Result.FINISHED;
    }

    private WikiPoi closest(Region scope, CollectibleKind type, Set<String> ignore, double x, double y, double z) {
        double best = Double.POSITIVE_INFINITY;
        WikiPoi next = null;
        for (var item : book.entries()) {
            if (!scope.includes(item.kind().region) || type != null && item.kind() != type
                    || book.found(item.id()) || ignore.contains(item.id())) continue;
            double distance = item.distanceSquared(x, y, z);
            if (distance < best) {
                best = distance;
                next = book.point(item.id());
            }
        }
        return next;
    }
}
